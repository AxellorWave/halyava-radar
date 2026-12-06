package org.halyavaradar.api;

import lombok.extern.slf4j.Slf4j;
import org.halyavaradar.core.polling.InvalidPollingRequestException;
import org.halyavaradar.core.polling.PollingAlreadyRunningException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;

@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(InvalidPollingRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse invalidRequest(InvalidPollingRequestException e) {
        return new ErrorResponse("Неверные параметры запроса", e.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse unreadableBody(HttpMessageNotReadableException e) {
        return new ErrorResponse("Некорректное тело запроса", e.getMostSpecificCause().getMessage());
    }

    @ExceptionHandler(PollingAlreadyRunningException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse alreadyRunning(PollingAlreadyRunningException e) {
        return new ErrorResponse("Опрос уже запущен", e.getMessage());
    }

    @ExceptionHandler(IOException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse readError(IOException e) {
        log.error("Не удалось прочитать файл с данными", e);
        return new ErrorResponse("Не удалось прочитать данные", e.getMessage());
    }
}
