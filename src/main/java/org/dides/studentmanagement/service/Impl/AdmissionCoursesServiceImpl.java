package org.dides.studentmanagement.service.Impl;

import org.dides.studentmanagement.model.AdmissionCourses;
import org.dides.studentmanagement.repo.CoursesRepo;
import org.dides.studentmanagement.service.AdmissionCoursesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.Locale;
import java.util.Set;

@Service
public class AdmissionCoursesServiceImpl implements AdmissionCoursesService {

    @Autowired
    private CoursesRepo coursesRepository;

    @Override
    public List<AdmissionCourses> getAllCourses() {
        return coursesRepository.findAll();
    }

    @Override
    public Optional<AdmissionCourses> getCourseById(Long courseId) {
        return coursesRepository.findById(courseId);
    }

    @Override
    public AdmissionCourses createCourse(AdmissionCourses course) {
        validateConfiguration(course);
        // Validate course name uniqueness
        if (course.getCourseName() != null) {
            Optional<AdmissionCourses> existing = coursesRepository.findByCourseName(course.getCourseName());
            if (existing.isPresent()) {
                throw new RuntimeException("Course with name '" + course.getCourseName() + "' already exists");
            }
        }

        // Set default values for checkboxes if not provided
        if (course.getIsFree() == null) {
            course.setIsFree(false);
        }
        if (course.getActive() == null) {
            course.setActive(true);
        }

        return coursesRepository.save(course);
    }

    @Override
    public AdmissionCourses updateCourse(Long courseId, AdmissionCourses course) {
        validateConfiguration(course);
        Optional<AdmissionCourses> existingCourse = coursesRepository.findById(courseId);

        if (existingCourse.isPresent()) {
            AdmissionCourses updatedCourse = existingCourse.get();

            coursesRepository.findByCourseName(course.getCourseName())
                    .filter(match -> !match.getId().equals(courseId))
                    .ifPresent(match -> { throw new IllegalArgumentException("A programme with that name already exists"); });

            // Update fields
            updatedCourse.setCourseName(course.getCourseName());
            if (course.getHeadOfDepartment() != null) {
                updatedCourse.setHeadOfDepartment(course.getHeadOfDepartment());
            }
            updatedCourse.setCourseType(course.getCourseType());
            updatedCourse.setNatureOfCourse(course.getNatureOfCourse());
            updatedCourse.setIsFree(course.getIsFree());
            updatedCourse.setActive(course.getActive());

            return coursesRepository.save(updatedCourse);
        } else {
            throw new RuntimeException("Course not found with id: " + courseId);
        }
    }

    private void validateConfiguration(AdmissionCourses course) {
        String name = course.getCourseName() == null ? "" : course.getCourseName().strip();
        String type = course.getCourseType() == null ? "" : course.getCourseType().strip().toUpperCase(Locale.ROOT);
        if (name.isEmpty() || name.length() > 180) {
            throw new IllegalArgumentException("Enter a programme name of up to 180 characters");
        }
        if (!Set.of("CERTIFICATE", "DIPLOMA", "VETA", "SHORT").contains(type)) {
            throw new IllegalArgumentException("Choose an NTA certificate, NTA diploma or VETA course type");
        }
        if ("VETA".equals(type) && !("Long".equalsIgnoreCase(course.getNatureOfCourse())
                || "Short".equalsIgnoreCase(course.getNatureOfCourse()))) {
            throw new IllegalArgumentException("Choose Long or Short for a VETA course");
        }
        if (course.getHeadOfDepartment() != null) {
            String head = course.getHeadOfDepartment().strip();
            if (head.length() > 180) {
                throw new IllegalArgumentException("Enter a Head of Department name of up to 180 characters");
            }
            course.setHeadOfDepartment(head);
        }
        course.setCourseName(name);
        course.setCourseType(type);
        if (!"VETA".equals(type)) course.setNatureOfCourse(null);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void deleteCourse(Long courseId) {
        var course = coursesRepository.findById(courseId)
                .orElseThrow(() -> new IllegalArgumentException("Programme not found"));
        if (Boolean.TRUE.equals(course.getActive()) || !course.getSubjects().isEmpty()) {
            throw new IllegalStateException("Close the programme to applications and remove unused subjects before deleting it");
        }
        coursesRepository.delete(course);
    }

    @Override
    public List<AdmissionCourses> getCoursesByType(String courseType) {
        return coursesRepository.findByCourseType(courseType);
    }

    @Override
    public List<AdmissionCourses> getFreeCourses() {
        return coursesRepository.findByIsFree(true);
    }

    @Override
    public List<AdmissionCourses> getActiveCourses() {
        return coursesRepository.findByActive(true);
    }

    @Override
    public List<AdmissionCourses> getCoursesByTypeAndNature(String courseType, String natureOfCourse) {
        return coursesRepository.findByCourseTypeAndNatureOfCourse(courseType, natureOfCourse);
    }

    @Override
    public AdmissionCourses toggleCourseStatus(Long courseId) {
        Optional<AdmissionCourses> course = coursesRepository.findById(courseId);
        if (course.isPresent()) {
            AdmissionCourses updatedCourse = course.get();
            updatedCourse.setActive(!updatedCourse.getActive());
            return coursesRepository.save(updatedCourse);
        } else {
            throw new RuntimeException("Course not found with id: " + courseId);
        }
    }

    @Override
    public AdmissionCourses toggleCourseFreeStatus(Long courseId) {
        Optional<AdmissionCourses> course = coursesRepository.findById(courseId);
        if (course.isPresent()) {
            AdmissionCourses updatedCourse = course.get();
            updatedCourse.setIsFree(!updatedCourse.getIsFree());
            return coursesRepository.save(updatedCourse);
        } else {
            throw new RuntimeException("Course not found with id: " + courseId);
        }
    }
}