package com.farmers2customers.common.error;

import java.time.Instant;
import java.util.List;

/**
 * Standard error envelope matching docs/api/openapi.yaml Error schema:
 * {type,title,status,detail,code,errors[{field,message}]}.
 */
public record ErrorResponse(
        String type,
        String title,
        int status,
        String detail,
        String code,
        Instant timestamp,
        List<FieldErrorItem> errors) {

    public record FieldErrorItem(String field, String message) {}

    public static ErrorResponse of(ApiException ex) {
        List<FieldErrorItem> items = ex.fieldErrors().stream()
                .map(fe -> new FieldErrorItem(fe.field(), fe.message()))
                .toList();
        return new ErrorResponse(
                "about:blank",
                ex.status().getReasonPhrase(),
                ex.status().value(),
                ex.getMessage(),
                ex.code().name(),
                Instant.now(),
                items.isEmpty() ? null : items);
    }

    public static ErrorResponse of(int status, String title, String detail, String code) {
        return new ErrorResponse("about:blank", title, status, detail, code, Instant.now(), null);
    }
}
