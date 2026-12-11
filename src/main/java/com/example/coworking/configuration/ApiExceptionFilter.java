package com.example.coworking.configuration;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
@Slf4j
public class ApiExceptionFilter extends OncePerRequestFilter {
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (Exception exception) {
            log.error("Ошибка обработки API до формирования ответа", exception);
            if (response.isCommitted()) {
                throw new ServletException("Ответ уже отправлен", exception);
            }
            boolean unavailable = exception instanceof DataAccessResourceFailureException
                    || exception instanceof CannotCreateTransactionException;
            int status = unavailable ? 503 : 500;
            String message = unavailable ? "База данных временно недоступна"
                    : "Внутренняя ошибка сервера. Повторите попытку позже";
            response.resetBuffer();
            response.setStatus(status);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"statusCode\":" + status + ",\"message\":\"" + message + "\"}");
        }
    }
}
