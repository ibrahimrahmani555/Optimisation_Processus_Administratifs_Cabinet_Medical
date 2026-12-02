package ma.cabinetmedical.user;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class UserManagementRuleException extends RuntimeException {
    public UserManagementRuleException(String message) {
        super(message);
    }
}
