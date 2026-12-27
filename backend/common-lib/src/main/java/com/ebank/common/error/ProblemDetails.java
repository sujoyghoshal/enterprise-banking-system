package com.ebank.common.error;

import com.ebank.common.web.RequestIdFilter;
import java.net.URI;
import java.time.Instant;
import org.slf4j.MDC;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Builds the single error format used by every service (RFC 9457 problem details + code/requestId/timestamp). */
public final class ProblemDetails {

    private ProblemDetails() {
    }

    public static ProblemDetail of(HttpStatusCode status, String code, String detail, String path) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create("https://ebank.example/errors/" + code.toLowerCase().replace('_', '-')));
        if (path != null) {
            pd.setInstance(URI.create(path));
        }
        pd.setProperty("code", code);
        pd.setProperty("timestamp", Instant.now().toString());
        String requestId = MDC.get(RequestIdFilter.MDC_KEY);
        if (requestId != null) {
            pd.setProperty("requestId", requestId);
        }
        return pd;
    }
}
