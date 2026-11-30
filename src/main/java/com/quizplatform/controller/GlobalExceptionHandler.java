package com.quizplatform.controller;

import com.quizplatform.exception.QuizNotFoundException;
import com.quizplatform.util.SessionAuth;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.NoSuchElementException;

/** Converts expected application errors into safe page responses. */
@ControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(SessionAuth.UnauthenticatedException.class)
    public String unauthenticated() {
        return "redirect:/login";
    }

    @ExceptionHandler({SessionAuth.ForbiddenException.class, SecurityException.class})
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public String forbidden(Model model, HttpSession session) {
        SessionAuth.addUser(model, session);
        model.addAttribute("message", "You do not have permission to open this page.");
        return "error";
    }

    @ExceptionHandler({QuizNotFoundException.class, NoSuchElementException.class, EmptyResultDataAccessException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String notFound(Model model, HttpSession session) {
        SessionAuth.addUser(model, session);
        model.addAttribute("message", "The requested resource was not found.");
        return "error";
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String invalidRequest(Exception exception, Model model, HttpSession session) {
        SessionAuth.addUser(model, session);
        model.addAttribute("message", safeMessage(exception.getMessage()));
        return "error";
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String invalidFormValue(Model model, HttpSession session) {
        SessionAuth.addUser(model, session);
        model.addAttribute("message", "Please check the submitted values and try again.");
        return "error";
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    public String methodNotAllowed(Model model, HttpSession session) {
        SessionAuth.addUser(model, session);
        model.addAttribute("message", "That request method is not supported for this page.");
        return "error";
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public String unexpected(Model model, HttpSession session) {
        SessionAuth.addUser(model, session);
        model.addAttribute("message", "An unexpected error occurred. Please try again.");
        return "error";
    }

    private String safeMessage(String message) {
        return message == null || message.isBlank()
                ? "Please check the submitted values and try again."
                : message;
    }
}
