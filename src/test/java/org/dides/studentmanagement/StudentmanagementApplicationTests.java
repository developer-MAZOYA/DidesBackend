package org.dides.studentmanagement;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.dides.studentmanagement.enums.AdmissionStatus;
import org.dides.studentmanagement.enums.QualificationType;
import org.dides.studentmanagement.model.Admission;
import org.dides.studentmanagement.model.AdmissionCourses;
import org.dides.studentmanagement.model.Assessment;
import org.dides.studentmanagement.model.StudentProfile;
import org.dides.studentmanagement.model.Subject;
import org.dides.studentmanagement.model.Users;
import org.dides.studentmanagement.model.AdmissionEdu;
import org.dides.studentmanagement.model.AdmissionNextOfKin;
import org.dides.studentmanagement.model.AdmissionPersonInfo;
import org.dides.studentmanagement.repo.AdmissionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalDate;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@AutoConfigureMockMvc
class StudentmanagementApplicationTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private AdmissionRepository admissions;

	@Autowired
	private ObjectMapper mapper;

	@Autowired
	private EntityManager entityManager;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Autowired
    private org.dides.studentmanagement.service.AnnualRegistrationService registration;

    @Test
    @Transactional
    void adminPermissionChangesTakeEffectForAnExistingStaffToken() throws Exception {
        var account = new Users();
        account.setEmail("permission-test-" + UUID.randomUUID() + "@example.test");
        account.setPassword(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode("test-password"));
        account.setRole(org.dides.studentmanagement.enums.Roles.ACADEMIC);
        entityManager.persist(account);
        entityManager.flush();

        var login = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", account.getEmail(), "password", "test-password"))))
                .andExpect(status().isOk()).andReturn();
        String token = "Bearer " + mapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
        String path = "/admin/users/" + account.getId() + "/permissions";
        var admin = user("admin").authorities(new SimpleGrantedAuthority("ROLE_ADMIN"),
                new SimpleGrantedAuthority("ROLE_MANAGE"));

        mvc.perform(get("/list-All").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(put(path).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"permissions\":[]}")).andExpect(status().isForbidden());
        mvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"permissions\":[\"ROLE_MANAGE\"]}")).andExpect(status().isBadRequest());
        mvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"permissions\":[\"ACADEMIC_MANAGE\"]}")).andExpect(status().isOk());
        entityManager.flush();
        entityManager.clear();
        mvc.perform(get("/list-All").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"permissions\":[\"ACADEMIC_MANAGE\",\"USER_READ\"]}")).andExpect(status().isOk());
        mvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"permissions\":[\"USER_READ\",\"AUDIT_VIEW\"]}")).andExpect(status().isOk());
        entityManager.flush();
        entityManager.clear();
        mvc.perform(get("/list-All").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(get("/admin/activity").header("Authorization", token)
                        .param("search", "Effective permissions").param("method", "PUT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].detail").value("Effective permissions: AUDIT_VIEW, USER_READ"))
                .andExpect(jsonPath("$[0].target").value("id=" + account.getId()));
        mvc.perform(get("/admin/activity").with(user("student").roles("STUDENT")))
                .andExpect(status().isForbidden());

    }

    @Test
    @Transactional
    void editingAnEarlierSectionKeepsTheSavedApplicationCheckpoint() throws Exception {
        String email = "progress-" + UUID.randomUUID() + "@example.test";
        var started = mvc.perform(post("/api/admissions/Start").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("firstname", email, "lastname", "Applicant", "email", email))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currentStep").value("personal_info")).andReturn();
        long id = mapper.readTree(started.getResponse().getContentAsString()).get("admissionId").asLong();
        String root = "/api/admissions/" + id;
        String personal = mapper.writeValueAsString(Map.of(
                "firstname", email, "lastname", "Applicant", "email", email, "dateOfBirth", "2005-01-01",
                "sex", "FEMALE", "maritalStatus", "SINGLE", "citizenship", "Tanzanian",
                "homeAddress", "Home", "mobileNumber", "0700000000"));
        mvc.perform(put(root + "/personal-info").contentType(MediaType.APPLICATION_JSON).content(personal))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentStep").value("next_of_kin"));
        mvc.perform(put(root + "/next-of-kin").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Guardian","mobileNumber":"0700000001","residence":"Dodoma","relationship":"Parent"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentStep").value("education"));
        mvc.perform(put(root + "/education").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"qualificationType":"FTNA","fromYear":2020,"toYear":2022,"indexNumber":"S9999/0001"}]
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentStep").value("sponsor"));
        String sponsor = """
                {"hasSponsor":true,"sponsor":{
                  "sponsorType":"private","sponsorFullName":"Example Sponsor","sponsorPostalAddress":"Dodoma",
                  "sponsorMobileNumber":"0700000003","sponsorEmailAddress":"sponsor@example.test","applicantName":"Applicant"
                }}
                """;
        var firstSave = mvc.perform(put(root + "/sponsor").contentType(MediaType.APPLICATION_JSON).content(sponsor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentStep").value("course_selection"))
                .andExpect(jsonPath("$.hasSponsor").value(true)).andReturn();
        long sponsorId = mapper.readTree(firstSave.getResponse().getContentAsString()).get("sponsor").get("id").asLong();
        org.junit.jupiter.api.Assertions.assertTrue(sponsorId > 0);
        entityManager.flush();
        mvc.perform(put(root + "/sponsor").contentType(MediaType.APPLICATION_JSON)
                        .content(sponsor.replace("0700000003", "0700000004")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sponsor.id").value(sponsorId))
                .andExpect(jsonPath("$.sponsor.sponsorMobileNumber").value("0700000004"));
        entityManager.flush();
        mvc.perform(put(root + "/sponsor").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hasSponsor\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentStep").value("course_selection"));
        mvc.perform(put(root + "/personal-info").contentType(MediaType.APPLICATION_JSON)
                        .content(personal.replace("0700000000", "0700000002")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentStep").value("course_selection"));
        mvc.perform(get("/api/admissions/email/{email}", email))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentStep").value("course_selection"))
                .andExpect(jsonPath("$.hasSponsor").value(false))
                .andExpect(jsonPath("$.personalInfo.mobileNumber").value("0700000002"));
    }

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private org.dides.studentmanagement.service.AdmissionEmailService admissionEmail;

    @Test
    @Transactional
    void administratorCanResendTheSameCodeAfterApprovalMailFails() throws Exception {
        var record = new Admission();
        record.setApplicationNumber("MAIL-" + UUID.randomUUID());
        record.setStatus(AdmissionStatus.SUBMITTED);
        record.setSubmittedAt(LocalDateTime.now());
        var person = new AdmissionPersonInfo();
        person.setFirstname("Mail test " + UUID.randomUUID());
        person.setEmail("offer-test@example.test");
        record.setPersonalInfo(person);
        long id = admissions.saveAndFlush(record).getId();

        var approver = user("director@example.test").authorities(new SimpleGrantedAuthority("ROLE_DIRECTOR"),
                new SimpleGrantedAuthority("ADMISSION_APPROVE"));
        var admin = user("admin@example.test").authorities(new SimpleGrantedAuthority("ROLE_ADMIN"),
                new SimpleGrantedAuthority("ADMISSION_APPROVE"));
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("Test SMTP failure"))
                .doNothing().when(admissionEmail).send(org.mockito.ArgumentMatchers.any());

        mvc.perform(put("/api/admissions/{id}/approve", id).with(approver))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approvalEmailSent").value(false))
                .andExpect(jsonPath("$.confirmationCode").doesNotExist());

        String resend = "/api/admissions/{id}/resend-approval-email";
        mvc.perform(post(resend, id).with(approver)).andExpect(status().isForbidden());
        mvc.perform(post(resend, id).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationCode").doesNotExist());

        var messages = org.mockito.ArgumentCaptor.forClass(org.dides.studentmanagement.events.AdmissionEmailEvent.class);
        org.mockito.Mockito.verify(admissionEmail, org.mockito.Mockito.times(2)).send(messages.capture());
        var original = messages.getAllValues().getFirst();
        var retry = messages.getValue();
        org.junit.jupiter.api.Assertions.assertEquals("offer-test@example.test", retry.email());
        org.junit.jupiter.api.Assertions.assertTrue(retry.confirmationCode().matches("[0-9]{6}"));
        org.junit.jupiter.api.Assertions.assertEquals(original.confirmationCode(), retry.confirmationCode());
        org.junit.jupiter.api.Assertions.assertEquals("director@example.test", record.getDecisionBy());

        String wrongCode = retry.confirmationCode().equals("000000") ? "999999" : "000000";
        String wrongAttempt = mapper.writeValueAsString(Map.of("confirmationCode", wrongCode));
        for (int attempt = 0; attempt < 4; attempt++) {
            mvc.perform(post("/api/admissions/{id}/confirm", id).contentType(MediaType.APPLICATION_JSON).content(wrongAttempt))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/admissions/{id}/confirm", id).contentType(MediaType.APPLICATION_JSON).content(wrongAttempt))
                .andExpect(status().isTooManyRequests());


        mvc.perform(get("/api/admissions/email/{email}", retry.email()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.confirmationCode").doesNotExist());

        String linkPath = "/api/admissions/{id}/confirmation-link";
        mvc.perform(post(linkPath, id).with(approver)).andExpect(status().isForbidden());
        var issued = mvc.perform(post(linkPath, id).with(admin))
                .andExpect(status().isOk()).andReturn();
        String token = mapper.readTree(issued.getResponse().getContentAsString()).get("accessToken").asText();
        String offer = mapper.writeValueAsString(Map.of("accessToken", token));
        mvc.perform(post("/api/admissions/confirmation-offer").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accessToken\":\"invalid\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admissions/confirmation-offer").contentType(MediaType.APPLICATION_JSON).content(offer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.admissionId").value(id))
                .andExpect(jsonPath("$.confirmationCode").value(retry.confirmationCode()));

        record.setStatus(AdmissionStatus.CONFIRMED);
        admissions.saveAndFlush(record);
        mvc.perform(post("/api/admissions/confirmation-offer").contentType(MediaType.APPLICATION_JSON).content(offer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.confirmationCode").doesNotExist());
        mvc.perform(post(resend, id).with(admin)).andExpect(status().isConflict());
        org.mockito.Mockito.verifyNoMoreInteractions(admissionEmail);
    }

	@Test
	void contextLoads() {
	}

	@Test
	void anonymousLookupReachesValidationButCannotWriteToAnAdmission() throws Exception {
		mvc.perform(post("/api/necta/results").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest());

		mvc.perform(post("/api/admissions/42/education/necta")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"examinationType":"CSEE","examinationNumber":"S9999/0001","examinationYear":2022}
								"""))
				.andExpect(status().isForbidden());
	}

	@Test
	@Transactional
	void staffPreviewShowsSubmittedDetailsAndStudentCannotBrowseTheQueue() throws Exception {
		var record = new Admission();
		record.setApplicationNumber("TEST-" + UUID.randomUUID());
		record.setStatus(AdmissionStatus.SUBMITTED);
		record.setSubmittedAt(LocalDateTime.now());
		record.setAgreeTermsOfDides(true);
		var person = new AdmissionPersonInfo();
		person.setFirstname("Review");
		person.setEmail("admissions-preview@example.test");
		person.setHomeAddress("Dodoma, Example ward, Example street, 12A");
		record.setPersonalInfo(person);
		var kin = new AdmissionNextOfKin();
		kin.setName("Example guardian");
		record.setNextOfKin(kin);
		var education = new AdmissionEdu();
		education.setAdmission(record);
		education.setQualificationType(QualificationType.CSEE);
		education.setIndexNumber("S9999/0001");
		record.getEducationBackgrounds().add(education);
		var id = admissions.saveAndFlush(record).getId();

		var admissionsOfficer = user("review@example.test").authorities(
				new SimpleGrantedAuthority("ROLE_ADMISSIONUSER"), new SimpleGrantedAuthority("ADMISSION_READ"));
		mvc.perform(get("/api/admissions/review/{id}", id).with(admissionsOfficer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.personalInfo.homeAddress").value(person.getHomeAddress()))
				.andExpect(jsonPath("$.nextOfKin.name").value(kin.getName()))
				.andExpect(jsonPath("$.educationBackgrounds[0].indexNumber").value("S9999/0001"))
				.andExpect(jsonPath("$.agreeTermsOfDides").value(true));
		mvc.perform(get("/api/admissions").with(user("student@example.test").authorities(
				new SimpleGrantedAuthority("ROLE_STUDENT"), new SimpleGrantedAuthority("ADMISSION_READ"))))
				.andExpect(status().isForbidden());
		mvc.perform(get("/api/admissions/{id}", id)).andExpect(status().isForbidden());
	}

	@Test
	@Transactional
	void savingEducationTwiceKeepsOnlyTheLatestApplicantProvidedDetails() throws Exception {
		var draft = new Admission();
		draft.setApplicationNumber("TEST-" + UUID.randomUUID());
		var id = admissions.saveAndFlush(draft).getId();
		String body = mapper.writeValueAsString(List.of(Map.of(
				"qualificationType", "CSEE", "indexNumber", "S9999/0001", "points", "17",
				"subjectResults", mapper.writeValueAsString(List.of(Map.of("subject", "English", "grade", "C"))),
				"verificationStatus", "VERIFIED", "nectaVerified", true)));
		for (int attempt = 0; attempt < 2; attempt++) {
			mvc.perform(put("/api/admissions/{id}/education", id)
							.contentType(MediaType.APPLICATION_JSON).content(body))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.educationBackgrounds.length()").value(1))
					.andExpect(jsonPath("$.educationBackgrounds[0].verificationStatus").value("APPLICANT_PROVIDED"))
					.andExpect(jsonPath("$.educationBackgrounds[0].nectaVerified").value(false));
		}
	}

	@Test
	@Transactional
	void gradingUpdatesScoresAndTheStudentCanReadOneFinalResult() throws Exception {
		var course = new AdmissionCourses();
		course.setCourseName("Testing programme " + UUID.randomUUID());
		entityManager.persist(course);
		var account = new Users();
		account.setEmail("grading-" + UUID.randomUUID() + "@example.test");
		account.setFirstname("Sample");
		account.setPassword("fixture-password-hash");
		entityManager.persist(account);
		var student = new StudentProfile();
		student.setUser(account);
		student.setCourse(course);
		student.setCurrentYear(1);
		student.setCurrentSemester(1);
		entityManager.persist(student);
		var subject = new Subject();
		subject.setCourse(course);
		subject.setName("Example subject");
		subject.setSemester(1);
		subject.setCredits(3);
		entityManager.persist(subject);
		var assessment = new Assessment();
		assessment.setSubject(subject);
		assessment.setWeight(1.0);
		assessment.setMaxScore(100);
		assessment.setDateGiven(LocalDate.of(2026, 1, 16));
		entityManager.persist(assessment);
		entityManager.flush();

		var administrator = user("grading-admin@example.test").authorities(
				new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("COURSE_CREATE"),
                new SimpleGrantedAuthority("ACADEMIC_MANAGE"), new SimpleGrantedAuthority("FINANCE_CLEAR"));
        var studentSession = user(account.getEmail()).roles("STUDENT");
        mvc.perform(get("/api/academic/history").with(studentSession)).andExpect(status().isForbidden());
        mvc.perform(post("/api/registration/me/complete").with(studentSession)).andExpect(status().isConflict());
        mvc.perform(put("/api/registration/finance/{id}", student.getId()).with(studentSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountDue\":100,\"amountPaid\":100,\"reference\":\"TEST RECEIPT\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/registration/finance/{id}", student.getId()).with(administrator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registrationFee\":20,\"tuitionFee\":80,\"amountPaid\":100,\"reference\":\"TEST RECEIPT\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("READY"))
                .andExpect(jsonPath("$.finance.registrationFee").value(20))
                .andExpect(jsonPath("$.finance.tuitionFee").value(80))
                .andExpect(jsonPath("$.finance.amountDue").value(100))
                .andExpect(jsonPath("$.registrationNumber").doesNotExist());
        mvc.perform(post("/api/registration/me/complete").with(studentSession)).andExpect(status().isConflict());
        mvc.perform(get("/api/registration/me/photo").with(studentSession))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").isNotEmpty());
        var photo = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(200, 250, java.awt.image.BufferedImage.TYPE_INT_RGB),
                "png", photo);
        var passport = new org.springframework.mock.web.MockMultipartFile("photo", "passport.png", "image/png", photo.toByteArray());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/registration/me/photo")
                        .file("photo", new byte[]{1, 2, 3}).with(studentSession))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/registration/me/photo")
                        .file(passport).with(studentSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.photoUploaded").value(true));
        mvc.perform(post("/api/registration/me/complete").with(studentSession)).andExpect(status().isConflict());
        mvc.perform(put("/api/registration/certificates/{id}", student.getId()).with(administrator))
                .andExpect(status().isOk());
        byte[] savedPhoto = mvc.perform(get("/api/registration/me/photo").with(studentSession))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andReturn().getResponse().getContentAsByteArray();
        var portrait = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(savedPhoto));
        org.assertj.core.api.Assertions.assertThat(portrait.getWidth()).isEqualTo(400);
        org.assertj.core.api.Assertions.assertThat(portrait.getHeight()).isEqualTo(500);
        mvc.perform(get("/api/registration/me/photo")).andExpect(status().isForbidden());
        mvc.perform(post("/api/registration/me/complete").with(studentSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("REGISTERED"))
                .andExpect(jsonPath("$.registrationNumber").isNotEmpty());
        var lecturer = new Users();
        lecturer.setEmail("lecturer-" + UUID.randomUUID() + "@example.test");
        lecturer.setRole(org.dides.studentmanagement.enums.Roles.LECTURER);
        lecturer.setPassword("fixture-password-hash");
        entityManager.persist(lecturer);
        subject.setYearOfStudy(1);
        assessment.setDateGiven(LocalDate.now(java.time.ZoneId.of("Africa/Dar_es_Salaam")));
        var secondSemester = new Subject();
        secondSemester.setCourse(course);
        secondSemester.setName("Semester two subject");
        secondSemester.setYearOfStudy(1);
        secondSemester.setSemester(2);
        entityManager.persist(secondSemester);
        var laterYear = new Subject();
        laterYear.setCourse(course);
        laterYear.setName("Later year subject");
        laterYear.setYearOfStudy(2);
        laterYear.setSemester(2);
        entityManager.persist(laterYear);
        entityManager.flush();
        mvc.perform(get("/api/academic/my-subjects").with(studentSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].semester").value(1));
        mvc.perform(get("/api/academic/my-subjects").param("fullYear", "true").with(studentSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].semester").value(1))
                .andExpect(jsonPath("$[1].name").value("Semester two subject"));

        entityManager.flush();
        int year = registration.academicYear();
        var lecturerSession = user(lecturer.getEmail()).authorities(new SimpleGrantedAuthority("SCORE_ASSIGNED"));
        String firstScore = mapper.writeValueAsString(Map.of(
                "student", Map.of("id", student.getId()),
                "assessment", Map.of("id", assessment.getId()), "scoreObtained", 63));
        mvc.perform(post("/api/assessment-results").with(lecturerSession)
                        .contentType(MediaType.APPLICATION_JSON).content(firstScore))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/departments/academic/lecturers/{lecturer}/subjects/{subject}", lecturer.getId(), subject.getId())
                        .with(administrator))
                .andExpect(status().isOk());
        mvc.perform(put("/api/departments/academic/semesters/1").with(administrator)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"open\":false}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/assessment-results").with(lecturerSession)
                        .contentType(MediaType.APPLICATION_JSON).content(firstScore))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/departments/academic/semesters/1").with(administrator)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"open\":true}"))
                .andExpect(status().isOk());
		for (int score : List.of(63, 85)) {
			mvc.perform(post("/api/assessment-results").with(lecturerSession)
							.contentType(MediaType.APPLICATION_JSON)
							.content(mapper.writeValueAsString(Map.of(
									"student", Map.of("id", student.getId()),
									"assessment", Map.of("id", assessment.getId()), "scoreObtained", score))))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.student.user.password").doesNotExist());
			mvc.perform(post("/api/academic/calculate/{id}", subject.getId()).with(administrator)
							.param("studentId", student.getId().toString()).param("year", String.valueOf(year)).param("semester", "1"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.finalScore").value(score));
		}

		mvc.perform(get("/api/academic/history").with(user(account.getEmail()).roles("STUDENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].subjectName").value("Example subject"))
				.andExpect(jsonPath("$[0].finalScore").value(85));

        String permanentNumber = student.getRegistrationNumber();
        jdbc.update("UPDATE student_registration_photo SET academic_year = academic_year - 1 WHERE student_id = ?", student.getId());
        jdbc.update("UPDATE student_annual_registration SET academic_year = academic_year - 1 WHERE student_id = ?",
                student.getId());
        mvc.perform(get("/api/academic/history").with(studentSession)).andExpect(status().isForbidden());
        mvc.perform(post("/api/registration/me/complete").with(studentSession)).andExpect(status().isConflict());
        mvc.perform(put("/api/registration/finance/{id}", student.getId()).with(administrator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountDue\":0,\"amountPaid\":0,\"reference\":\"APPROVED WAIVER\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("READY"));
        mvc.perform(post("/api/registration/me/complete").with(studentSession)).andExpect(status().isConflict());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/registration/me/photo")
                        .file(passport).with(studentSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.photoUploaded").value(true));
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post("/api/registration/me/complete").with(studentSession))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.registrationNumber").value(permanentNumber))
                    .andExpect(jsonPath("$.yearOfStudy").value(2));
        }
        mvc.perform(get("/api/academic/history").with(studentSession)).andExpect(status().isOk());

        var warden = user("warden@example.test").authorities(new SimpleGrantedAuthority("ACCOMMODATION_MANAGE"));
        mvc.perform(put("/api/departments/accommodation/{id}", student.getId()).with(studentSession)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"room\":\"A01\",\"bed\":\"1\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/departments/accommodation/{id}", student.getId()).with(warden)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"room\":\"A01\",\"bed\":\"1\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/departments/accommodation").with(warden))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.registration_number == '" + permanentNumber + "')].room").isNotEmpty());

        mvc.perform(multipart("/api/departments/academic/timetables")
                        .file(new org.springframework.mock.web.MockMultipartFile("file", "exam.pdf", "application/pdf",
                                "%PDF-1.4".getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
                        .param("course", course.getId().toString()).param("yearOfStudy", "2")
                        .param("semester", "1").param("kind", "EXAM").with(administrator))
                .andExpect(status().isOk());
        mvc.perform(get("/api/departments/student/timetables/1/EXAM").with(studentSession))
                .andExpect(status().isOk());
        mvc.perform(get("/api/departments/student/timetables/1/TEACHING").with(studentSession))
                .andExpect(status().isNotFound());

        mvc.perform(put("/api/academic/progression-policy").with(administrator).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courseworkMin":50,"examMin":50,"supplementaryMin":50,"gpaMin":2,"scope":"CUMULATIVE"}
                                """))
                .andExpect(status().isOk());
        assessment.setType("TEST");
        assessment.setWeight(0.5);
        var exam = new Assessment();
        exam.setSubject(subject);
        exam.setType("EXAM");
        exam.setDateGiven(assessment.getDateGiven());
        exam.setWeight(0.5);
        exam.setMaxScore(100);
        entityManager.persist(exam);
        entityManager.flush();
        for (int[] marks : List.of(new int[]{20, 80}, new int[]{80, 20}, new int[]{20, 20})) {
            for (int index = 0; index < marks.length; index++) {
                long assessmentId = index == 0 ? assessment.getId() : exam.getId();
                mvc.perform(post("/api/assessment-results").with(administrator)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(mapper.writeValueAsString(Map.of("student", Map.of("id", student.getId()),
                                        "assessment", Map.of("id", assessmentId), "scoreObtained", marks[index]))))
                        .andExpect(status().isOk());
            }
            mvc.perform(post("/api/academic/calculate/{id}", subject.getId()).with(administrator)
                            .param("studentId", student.getId().toString()).param("year", String.valueOf(year)).param("semester", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.progressionStatus").value(marks[1] >= 50 ? "CARRY_OVER" : "SUPPLEMENTARY_REQUIRED"));
        }
        mvc.perform(get("/api/academic/my-assessments").with(administrator))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/academic/my-assessments").with(studentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(assessment.getId()))
                .andExpect(jsonPath("$[0].subjectId").value(subject.getId()))
                .andExpect(jsonPath("$[0].score").value(20))
                .andExpect(jsonPath("$[0].academicYear").value(year));
        mvc.perform(put("/api/academic/subject-result/{id}/supplementary", subject.getId()).with(administrator)
                        .param("studentId", student.getId().toString()).param("year", String.valueOf(year)).param("semester", "1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"percentage\":40}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.progressionStatus").value("CARRY_OVER"))
                .andExpect(jsonPath("$.examinationPercent").value(20))
                .andExpect(jsonPath("$.supplementaryPercent").value(40));
        mvc.perform(get("/api/academic/gpa").with(studentSession)).andExpect(status().isOk())
                .andExpect(jsonPath("$.progressionStatus").value("DISCO"));

        for (String kind : List.of("FINE", "EXTENDED_FEES")) {
            mvc.perform(post("/api/registration/finance/{id}/charges", student.getId()).with(administrator)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsString(Map.of("kind", kind, "description", "Test charge", "amount", 25000))))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/registration/me").with(studentSession)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("REGISTERED"))
                .andExpect(jsonPath("$.finance.amountDue").value(50000))
                .andExpect(jsonPath("$.charges.length()").value(2));

        String reportPath = "/api/student-reports/" + student.getId();
        byte[] statement = mvc.perform(get(reportPath + "/statement").with(administrator).param("year", String.valueOf(year)))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF)).andReturn().getResponse().getContentAsByteArray();
        String statementText = pdfText(statement);
        org.assertj.core.api.Assertions.assertThat(statementText).contains("Student financial statement", "50,000.00", permanentNumber);
        for (String kind : List.of("ONGOING", "FINALIST", "TRANSCRIPT")) {
            byte[] document = mvc.perform(get(reportPath + "/academic").with(administrator).param("type", kind))
                    .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF)).andReturn().getResponse().getContentAsByteArray();
            org.assertj.core.api.Assertions.assertThat(pdfText(document)).contains(permanentNumber, "Example subject", "Grade point summary");
        }
        mvc.perform(get(reportPath + "/statement").with(studentSession).param("year", String.valueOf(year)))
                .andExpect(status().isForbidden());
        mvc.perform(get(reportPath + "/academic").with(studentSession).param("type", "TRANSCRIPT"))
                .andExpect(status().isForbidden());

        Long chargeId = jdbc.queryForObject("""
                SELECT MIN(id) FROM annual_registration_charge WHERE student_id = ? AND academic_year = ?
                """, Long.class, student.getId(), year);
        mvc.perform(put("/api/registration/finance/{studentId}/charges/{chargeId}/void", student.getId(), chargeId)
                        .with(administrator).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Entered in error\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.charges.length()").value(2))
                .andExpect(jsonPath("$.charges[0].voidReason").value("Entered in error"))
                .andExpect(jsonPath("$.finance.amountDue").value(25000));
	}

    @Test
    @Transactional
    void curriculumCanBeEditedAndUnusedRecordsRemoved() throws Exception {
        var course = new AdmissionCourses();
        course.setCourseName("CRUD programme " + UUID.randomUUID());
        entityManager.persist(course);
        var admin = user("curriculum@example.test").authorities(
                new SimpleGrantedAuthority("COURSE_CREATE"), new SimpleGrantedAuthority("COURSE_UPDATE"),
                new SimpleGrantedAuthority("COURSE_DELETE"));
        var subject = new Subject();
        subject.setCourse(course);
        subject.setName("Temporary subject");
        subject.setYearOfStudy(1);
        subject.setSemester(1);
        subject.setCredits(3);
        entityManager.persist(subject);
        mvc.perform(put("/api/subjects/{id}", subject.getId()).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Edited subject","code":"EDIT-101","credits":4,"yearOfStudy":1,"semester":1}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Edited subject"));
        var assessment = new Assessment();
        assessment.setName("Original assessment");
        assessment.setSubject(subject);
        assessment.setDateGiven(LocalDate.of(2026, 10, 1));
        assessment.setMaxScore(100);
        assessment.setWeight(0.5);
        assessment.setType("TEST");
        entityManager.persist(assessment);
        mvc.perform(put("/api/assessments/{id}", assessment.getId()).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Updated assessment","type":"TEST","maxScore":100,"weight":0.75,"dateGiven":"2026-10-01"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated assessment"));
        mvc.perform(delete("/api/subjects/{id}", subject.getId()).with(admin)).andExpect(status().isConflict());
        mvc.perform(delete("/api/assessments/{id}", assessment.getId()).with(admin)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/subjects/{id}", subject.getId()).with(admin)).andExpect(status().isNoContent());
    }

    private String pdfText(byte[] document) throws java.io.IOException {
        var reader = new com.lowagie.text.pdf.PdfReader(document);
        try {
            return new com.lowagie.text.pdf.parser.PdfTextExtractor(reader).getTextFromPage(1);
        } finally {
            reader.close();
        }
    }
}
