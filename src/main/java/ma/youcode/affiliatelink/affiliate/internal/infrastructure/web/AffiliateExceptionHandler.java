package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;
import ma.youcode.affiliatelink.affiliate.internal.application.ParticipationException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AffiliateExceptionHandler {

    @ExceptionHandler(ParticipationException.class)
    public ResponseEntity<ProblemDetail> handleParticipationException(
            ParticipationException exception,
            HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                exception.getStatus(),
                exception.getMessage()
        );
        problem.setTitle(exception.getStatus().getReasonPhrase());
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", exception.getCode());
        return ResponseEntity.status(exception.getStatus()).body(problem);
    }
}
