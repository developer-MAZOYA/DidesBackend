package org.dides.studentmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.dides.studentmanagement.enums.Roles;

import java.util.Set;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UserDTO {
    private Long Id;
    private String firstname;
    private String lastname;
    private String email;
    private String password;
    private Roles role;
    private Set<String> permissions;

    public Set<org.dides.studentmanagement.enums.Permission> getRolePermissions() {
        return role == null ? Set.of() : role.getPermissions();
    }
}
