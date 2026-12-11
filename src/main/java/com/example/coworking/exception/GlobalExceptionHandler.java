package com.example.coworking.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.sql.SQLException;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(DomainException.class)
    ResponseEntity<AppError> domain(DomainException exception) {
        return error(exception.getStatus(), exception.getMessage());
    }

    @ExceptionHandler(EntityNotFoundException.class)
    ResponseEntity<AppError> notFound(EntityNotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(EmailAlreadyExistsException.class)
    ResponseEntity<AppError> emailConflict(EmailAlreadyExistsException exception) {
        return error(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<AppError> loginFailed() {
        return error(HttpStatus.UNAUTHORIZED, "Неверные данные для входа или учётная запись заблокирована");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<AppError> forbidden() {
        return error(HttpStatus.FORBIDDEN, "У вас нет доступа к этой операции");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<AppError> validation(MethodArgumentNotValidException exception) {
        String fields = exception.getBindingResult().getFieldErrors().stream()
                .map(field -> field.getField() + " — " + field.getDefaultMessage())
                .distinct()
                .collect(Collectors.joining(", "));
        return error(HttpStatus.BAD_REQUEST, "Проверьте поля: " + fields);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class})
    ResponseEntity<AppError> badRequest() {
        return error(HttpStatus.BAD_REQUEST, "Проверьте формат и обязательные параметры запроса");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<AppError> versionConflict() {
        return error(HttpStatus.CONFLICT, "Бронь уже изменилась. Обновите список");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<AppError> dataConflict(DataIntegrityViolationException exception) {
        Throwable cause = exception.getMostSpecificCause();
        if (cause instanceof SQLException sql && "23P01".equals(sql.getSQLState())) {
            return error(HttpStatus.CONFLICT, "Это время уже занято");
        }
        return error(HttpStatus.CONFLICT, "Данные уже существуют или связаны с другими записями");
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class})
    ResponseEntity<AppError> databaseUnavailable(Exception exception) {
        log.error("База данных недоступна", exception);
        return error(HttpStatus.SERVICE_UNAVAILABLE, "База данных временно недоступна");
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<AppError> requestStatus(ResponseStatusException exception) {
        HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
        String message = status == HttpStatus.NOT_FOUND ? "Адрес не найден" : "Запрос не удалось обработать";
        return error(status, message);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<AppError> unexpected(Exception exception) {
        if (exception instanceof org.springframework.web.ErrorResponse response) {
            HttpStatus status = HttpStatus.valueOf(response.getStatusCode().value());
            return error(status, switch (status) {
                case NOT_FOUND -> "Адрес не найден";
                case METHOD_NOT_ALLOWED -> "Этот способ обращения к адресу не поддерживается";
                case UNSUPPORTED_MEDIA_TYPE -> "Проверьте формат отправляемых данных";
                default -> "Запрос не удалось обработать";
            });
        }
        log.error("Неожиданная ошибка обработки запроса", exception);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Внутренняя ошибка сервера. Повторите попытку позже");
    }

    private ResponseEntity<AppError> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new AppError(status.value(), message));
    }
}
