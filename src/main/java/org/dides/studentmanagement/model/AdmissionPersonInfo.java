package org.dides.studentmanagement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.dides.studentmanagement.enums.MaritalStatus;
import org.dides.studentmanagement.enums.Sex;

import java.util.Date;
import java.util.UUID;

@Setter
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Table(name="PersonalInfo")
@Entity
public class AdmissionPersonInfo {

    @Id
    @GeneratedValue(strategy= GenerationType.IDENTITY)
    private Long id;
    @Column(
            name = "uuid",
            nullable = false,
            unique = true,
            updatable = false,
            length = 36
    )
    private String uuid;

    @PrePersist
    protected void onCreate() {
        if (uuid == null || uuid.isBlank()) {
            uuid = UUID.randomUUID().toString();
        }
    }
    @Column(unique = true,nullable = false)
    private String firstname;
    private String lastname;
    private boolean disability;

    @Enumerated(EnumType.STRING)
    private MaritalStatus maritalStatus;

    private Date dateOfBirth;

    @Enumerated(EnumType.STRING)
    private Sex sex;

    private String citizenship;
    private String homeAddress;
    private String mobileNumber;
    private String email;
    private String contactAddress;

    @OneToOne(mappedBy = "personalInfo")
    @JsonIgnore
    private Admission admission;
}
