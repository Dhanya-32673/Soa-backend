package com.klu.service;

import com.klu.dto.BookSummaryDto;
import com.klu.exception.ReservationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class BookCatalogClient {

    private static final Logger log = LoggerFactory.getLogger(BookCatalogClient.class);

    private final RestTemplate restTemplate;

    public BookCatalogClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public BookSummaryDto getBook(Long bookId) {
        try {
            BookSummaryDto book = restTemplate.getForObject(
                    "http://BOOKSERVICE/books/" + bookId,
                    BookSummaryDto.class
            );
            if (book == null) {
                throw new ReservationException(HttpStatus.NOT_FOUND, "Book not found with id: " + bookId);
            }
            return book;
        } catch (ReservationException ex) {
            throw ex;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ReservationException(HttpStatus.NOT_FOUND, "Book not found with id: " + bookId);
        } catch (HttpClientErrorException ex) {
            HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
            throw new ReservationException(
                    status != null ? status : HttpStatus.BAD_REQUEST,
                    "Book Service rejected request: " + ex.getResponseBodyAsString()
            );
        } catch (Exception ex) {
            log.error("Failed to fetch book {} from BookService: {}", bookId, ex.getMessage());
            throw new ReservationException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Book Service unavailable: " + ex.getMessage()
            );
        }
    }

    public Map<Long, BookSummaryDto> getAllBooksMapBestEffort() {
        try {
            BookSummaryDto[] books = restTemplate.getForObject(
                    "http://BOOKSERVICE/books",
                    BookSummaryDto[].class
            );
            if (books == null) {
                return Collections.emptyMap();
            }
            Map<Long, BookSummaryDto> map = new LinkedHashMap<>();
            for (BookSummaryDto book : books) {
                if (book != null && book.getBookId() != null) {
                    map.put(book.getBookId(), book);
                }
            }
            return map;
        } catch (Exception ex) {
            log.warn("Unable to fetch book catalog list for enrichment (falling back to snapshot titles): {}", ex.getMessage());
            return Collections.emptyMap();
        }
    }

    public void verifyUserExists(Long userId) {
        if (userId == null || userId <= 0) {
            throw new ReservationException(HttpStatus.BAD_REQUEST, "Invalid user ID");
        }
        try {
            ResponseEntity<String> response = restTemplate.getForEntity(
                    "http://USERSERVICE/users/" + userId,
                    String.class
            );
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new ReservationException(HttpStatus.NOT_FOUND, "User not found with id: " + userId);
            }
        } catch (ReservationException ex) {
            throw ex;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ReservationException(HttpStatus.NOT_FOUND, "User not found with id: " + userId);
        } catch (HttpClientErrorException ex) {
            HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
            throw new ReservationException(
                    status != null ? status : HttpStatus.BAD_REQUEST,
                    "User Service rejected verification: " + ex.getResponseBodyAsString()
            );
        } catch (Exception ex) {
            log.error("Failed to verify user {} in UserService: {}", userId, ex.getMessage());
            throw new ReservationException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "User Service unavailable: " + ex.getMessage()
            );
        }
    }

    public void incrementBookCopies(Long bookId) {
        try {
            restTemplate.put("http://BOOKSERVICE/books/" + bookId + "/return", null);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ReservationException(HttpStatus.NOT_FOUND, "Book not found with id: " + bookId);
        } catch (HttpClientErrorException ex) {
            HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
            throw new ReservationException(
                    status != null ? status : HttpStatus.BAD_REQUEST,
                    "Book Service rejected return increment: " + ex.getResponseBodyAsString()
            );
        } catch (Exception ex) {
            log.error("Failed to increment book {} copies in BookService: {}", bookId, ex.getMessage());
            throw new ReservationException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Book Service unavailable: " + ex.getMessage()
            );
        }
    }
}
