#!/usr/bin/env bash
# DIDES student management smoke test
# Run with:  ADMIN_PASSWORD='your-password' bash smoke.sh

set -u

BASE="http://localhost:9090"
ADMIN_LOGIN="admin@dides.local"
ADMIN_PASSWORD="${ADMIN_PASSWORD:?run with: ADMIN_PASSWORD='your-password' bash smoke.sh}"
ROLE_TEST="STUDENT"
CLEANUP="0"

command -v jq >/dev/null 2>&1 || { echo "jq is required: brew install jq"; exit 1; }

PASS=0
FAIL=0
BODY=$(mktemp)
trap 'rm -f "$BODY"' EXIT
STATUS=""
RESP=""
TS="$(date +%s)$RANDOM"

# ---------- HTTP helpers ----------

call() {  # METHOD PATH [TOKEN] [JSON]
  local method=$1 path=$2 token=${3:-} json=${4:-}
  local args=(-sS -g -o "$BODY" -w '%{http_code}' --connect-timeout 5
              -X "$method" "$BASE$path" -H 'Content-Type: application/json')
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$json" ]  && args+=(--data-raw "$json")
  STATUS=$(curl "${args[@]}" 2>/dev/null) || STATUS="000"
  RESP=$(cat "$BODY" 2>/dev/null)
}

# Non-fatal check. EXPECTED may list alternatives, e.g. "400|403"
check() {  # NAME EXPECTED
  local name=$1 expected=$2
  if [[ "|$expected|" == *"|$STATUS|"* ]]; then
    PASS=$((PASS + 1))
    printf 'PASS  %-48s [%s]\n' "$name" "$STATUS"
  else
    FAIL=$((FAIL + 1))
    printf 'FAIL  %-48s expected %s, got %s\n      %s\n' "$name" "$expected" "$STATUS" "${RESP:0:300}"
  fi
}

# Fatal check for setup steps. Stops the run if the status is wrong.
must() {  # EXPECTED NAME
  if [[ "$STATUS" == "$1" ]]; then
    PASS=$((PASS + 1))
    printf 'PASS  %-48s [%s]\n' "$2" "$STATUS"
  else
    echo "SETUP FAILED  $2: expected $1, got $STATUS"
    echo "      ${RESP:0:300}"
    exit 1
  fi
}

fail_setup() {  # MESSAGE
  echo "SETUP FAILED  $1"
  echo "      ${RESP:0:300}"
  exit 1
}

section() { echo; echo "== $1 =="; }

# ---------- JSON helpers ----------

login_body() {  # EMAIL PASSWORD
  jq -cn --arg e "$1" --arg p "$2" '{email: $e, password: $p}'
}

token_of() {
  echo "$RESP" | jq -r '.accessToken // .token // .access_token // .jwt // empty' 2>/dev/null
}

id_of() {
  echo "$RESP" | jq -r '.id // .userId // .courseId // .subjectId // .assessmentId // empty' 2>/dev/null
}

id_by_email() {  # EMAIL
  echo "$RESP" | jq -r --arg e "$1" \
    '[.. | objects | select(.email? == $e)] | .[0].id // empty' 2>/dev/null
}

# Returns the value as a JSON number if numeric, otherwise null
jnum() {
  if [[ "$1" =~ ^[0-9]+$ ]]; then echo "$1"; else echo "null"; fi
}

# ---------- Setup ----------

section "Setup"

# 1. Log in as admin
call POST /auth/login "" "$(login_body "$ADMIN_LOGIN" "$ADMIN_PASSWORD")"
must 200 "admin login"
ADMIN_TOKEN=$(token_of)
[ -n "$ADMIN_TOKEN" ] || fail_setup "admin login returned no token field"

# 2. Create the test student through the admin endpoint
NEW_EMAIL="smoke.${TS}@example.com"
NEW_PASS="SmokeTest-${TS}!"

call POST /admin/users "$ADMIN_TOKEN" "$(jq -cn --arg e "$NEW_EMAIL" --arg p "$NEW_PASS" \
  '{firstname: "Smoke", lastname: "Student", email: $e, password: $p, role: "STUDENT"}')"
must 201 "admin creates student"

# 3. Find the new user's id (the create response does not return id)
call GET /list-All "$ADMIN_TOKEN"
must 200 "admin lists users"
NEW_ID=$(jnum "$(id_by_email "$NEW_EMAIL")")
[ "$NEW_ID" != "null" ] || fail_setup "no numeric id for $NEW_EMAIL in /list-All"
PASS=$((PASS + 1))
printf 'PASS  %-48s [%s]\n' "looked up new user id" "$NEW_ID"

# 4. Log in as the new student
call POST /auth/login "" "$(login_body "$NEW_EMAIL" "$NEW_PASS")"
must 200 "student login"
STUDENT_TOKEN=$(token_of)
[ -n "$STUDENT_TOKEN" ] || fail_setup "student login returned no token field"

# ---------- Auth ----------

section "Auth"
call POST /auth/login "" "$(login_body "$ADMIN_LOGIN" "wrong-password-$TS")"
check "wrong password rejected" 401
call POST /auth/register "" '{}'
check "empty register body rejected" "400|403"

# ---------- Users ----------

section "Users"
call GET /list-All "$ADMIN_TOKEN"
check "admin lists users" 200
call GET /list-All "$STUDENT_TOKEN"
check "student cannot list users" 403
call GET /list-All ""
check "anonymous cannot list users" "401|403"

call GET "/get-user/$NEW_ID" "$ADMIN_TOKEN"
check "admin reads any user" 200
call GET "/get-user/$NEW_ID" "$STUDENT_TOKEN"
check "student reads own profile" 200
call GET /get-user/999999999 "$ADMIN_TOKEN"
check "unknown user returns 404" 404

call POST /admin/users "$ADMIN_TOKEN" "$(jq -cn --arg e "created.${TS}@example.com" \
  '{firstname: "Created", lastname: "ByAdmin", email: $e, password: "CreatedUser-2026!", role: "STUDENT"}')"
check "admin creates user" 201
call POST /admin/users "$STUDENT_TOKEN" \
  '{"firstname":"X","lastname":"Y","email":"x@example.com","password":"Xxxxxxxxxxxx1!","role":"STUDENT"}'
check "student cannot create user" 403

call PUT "/update-user/$NEW_ID" "$ADMIN_TOKEN" '{"firstname":"Renamed"}'
check "admin updates user" 200
call PUT "/update-user/$NEW_ID" "$STUDENT_TOKEN" '{"firstname":"Hacked"}'
check "student cannot update another user" 403

call PUT "/admin/users/$NEW_ID/role" "$ADMIN_TOKEN" '{"role":"NOT_A_ROLE"}'
check "invalid role rejected" 400
call PUT "/admin/users/$NEW_ID/role" "$ADMIN_TOKEN" "{\"role\":\"$ROLE_TEST\"}"
check "admin assigns role" 200
call PUT "/admin/users/$NEW_ID/role" "$STUDENT_TOKEN" "{\"role\":\"$ROLE_TEST\"}"
check "student cannot assign roles" 403

# ---------- Courses ----------

section "Courses"
COURSE_JSON=$(jq -cn --arg n "Smoke Course $TS" '{courseName:$n,courseType:"DIPLOMA",natureOfCourse:"REGULAR",active:true,isFree:false}')

call POST /courses/AddCourse "$ADMIN_TOKEN" "$COURSE_JSON"
must 201 "admin creates course"
COURSE_ID=$(jnum "$(id_of)")
[ "$COURSE_ID" != "null" ] || fail_setup "course created but no numeric id returned"

call POST /courses/AddCourse "$STUDENT_TOKEN" "$COURSE_JSON"
check "student cannot create course" 403
call GET /courses/CoursesAll ""
check "list courses (public)" 200
call GET "/courses/Course/$COURSE_ID" ""
check "get course by id (public)" 200
call GET /courses/Course/999999999 ""
check "unknown course returns 404" 404

call PUT "/courses/Course-Update/$COURSE_ID" "$ADMIN_TOKEN" "$COURSE_JSON"
check "admin updates course" 200
call PUT "/courses/Course-Update/$COURSE_ID" "$STUDENT_TOKEN" "$COURSE_JSON"
check "student cannot update course" 403

call GET /courses/free ""
check "list free courses" 200
call GET /courses/active ""
check "list active courses" 200
call GET "/courses/Course/type/DIPLOMA" ""
check "filter courses by type" 200
call GET "/courses/filter-by-type-nature/filter?courseType=DIPLOMA" ""
check "filter by type only" 200
call GET "/courses/filter-by-type-nature/filter?courseType=DIPLOMA&natureOfCourse=REGULAR" ""
check "filter by type and nature" 200

call PATCH "/courses/course/$COURSE_ID/toggle-active" ""
check "toggle-active rejects anonymous" "401|403"
call PATCH "/courses/course/$COURSE_ID/toggle-free" ""
check "toggle-free rejects anonymous" "401|403"

# ---------- Subjects ----------

section "Subjects"
SUBJ_JSON=$(jq -cn --argjson c "$COURSE_ID" --arg n "Smoke Subject $TS" '{name:$n,course:{id:$c}}')

call POST /api/subjects "$ADMIN_TOKEN" "$SUBJ_JSON"
must 200 "admin creates subject"
echo "DEBUG subject response: [$RESP]"
echo "DEBUG jq subject id: [$(echo "$RESP" | jq -r '.id // empty' 2>&1)]"
echo "DEBUG id_of result: [$(id_of)]"
SUBJ_ID=$(jnum "$(id_of)")
echo "DEBUG SUBJ_ID: [$SUBJ_ID]"
[ "$SUBJ_ID" != "null" ] || fail_setup "subject created but no numeric id returned"

call POST /api/subjects "$STUDENT_TOKEN" "$SUBJ_JSON"
check "student cannot create subject" 403
call GET "/api/subjects/course/$COURSE_ID" ""
check "list subjects by course (public)" 200

# ---------- Assessments ----------

section "Assessments"
ASSESS_JSON=$(jq -cn --argjson s "$SUBJ_ID" '{name: "Smoke CA", weight: 30, subject: {id: $s}}')

call POST /api/assessments "$ADMIN_TOKEN" "$ASSESS_JSON"
must 200 "admin creates assessment"
ASSESS_ID=$(jnum "$(id_of)")
[ "$ASSESS_ID" != "null" ] || fail_setup "assessment created but no numeric id returned"

call POST /api/assessments "$STUDENT_TOKEN" "$ASSESS_JSON"
check "student cannot create assessment" 403
call GET "/api/assessments/subject/$SUBJ_ID" ""
check "list assessments by subject (public)" 200

# ---------- Student profiles ----------

section "Student profiles"
PROFILE_JSON=$(jq -cn --argjson u "$NEW_ID" --argjson c "$COURSE_ID" \
  '{user: {id: $u}, course: {id: $c}, currentYear: 1, currentSemester: 1}')

call POST /api/student-profiles "$ADMIN_TOKEN" "$PROFILE_JSON"
must 200 "admin creates student profile"
PROFILE_ID=$(jnum "$(id_of)")
[ "$PROFILE_ID" != "null" ] || fail_setup "profile created but no numeric id returned"

REG_NO=$(echo "$RESP" | jq -r '.registrationNumber // empty')
if [[ "$REG_NO" =~ ^DIDES-[0-9]{5}-[0-9]{4}$ ]]; then
  PASS=$((PASS + 1)); printf 'PASS  %-48s [%s]\n' "registration number format" "$REG_NO"
else
  FAIL=$((FAIL + 1)); echo "FAIL  registration number format: got '$REG_NO'"
fi

call POST /api/student-profiles "$ADMIN_TOKEN" "$PROFILE_JSON"
check "duplicate profile for same user rejected" 409
call POST /api/student-profiles "$STUDENT_TOKEN" "$PROFILE_JSON"
check "student cannot create profile" 403
call GET /api/student-profiles "$ADMIN_TOKEN"
check "admin lists profiles" 200
call GET /api/student-profiles "$STUDENT_TOKEN"
check "student cannot list profiles" 403

# ---------- Assessment results ----------

section "Assessment results"
RESULT_JSON=$(jq -cn --argjson a "$ASSESS_ID" --argjson s "$PROFILE_ID" \
  '{assessment: {id: $a}, student: {id: $s}, score: 72}')

call POST /api/assessment-results "$ADMIN_TOKEN" "$RESULT_JSON"
check "admin records result" 200
call POST /api/assessment-results "$STUDENT_TOKEN" "$RESULT_JSON"
check "student cannot record result" 403
call GET "/api/assessment-results/assessment/$ASSESS_ID" "$ADMIN_TOKEN"
check "admin lists results" 200
call GET "/api/assessment-results/assessment/$ASSESS_ID" "$STUDENT_TOKEN"
check "student cannot list results" 403

# ---------- Academic ----------

section "Academic"
call GET /api/academic/my-subjects "$STUDENT_TOKEN"
check "student sees own subjects" 200
call GET /api/academic/results "$STUDENT_TOKEN"
check "student sees own results" 200
call GET /api/academic/gpa "$STUDENT_TOKEN"
check "student sees own GPA" 200
call GET /api/academic/gpa ""
check "GPA rejects anonymous" "401|403"

YEAR=$(date +%Y)
CALC="/api/academic/calculate/$SUBJ_ID?studentId=$PROFILE_ID&year=$YEAR&semester=1"
call POST "$CALC" "$ADMIN_TOKEN"
check "admin calculates subject result" 200
call POST "$CALC" "$STUDENT_TOKEN"
check "student cannot calculate result" 403

# ---------- Cleanup (optional) ----------

if [ "$CLEANUP" = "1" ]; then
  section "Cleanup"
  call DELETE "/api/subjects/$SUBJ_ID" "$STUDENT_TOKEN"
  check "student cannot delete subject" 403
  call DELETE "/api/subjects/$SUBJ_ID" "$ADMIN_TOKEN"
  check "admin deletes subject" 204
  call DELETE "/courses/Course-Delete/$COURSE_ID" "$ADMIN_TOKEN"
  check "admin deletes course" 204
fi

echo
echo "Passed: $PASS   Failed: $FAIL"
[ "$FAIL" -eq 0 ] || exit 1
