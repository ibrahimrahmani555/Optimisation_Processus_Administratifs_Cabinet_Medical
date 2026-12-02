package ma.cabinetmedical.user;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class DuplicateUserEmailException extends RuntimeException {
    public DuplicateUserEmailException() {
        super("Cette adresse e-mail est déjà utilisée");
    }
}
