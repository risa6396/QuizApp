package com.quiz.controller;

import com.quiz.dto.ManualQuizRequest;
import com.quiz.dto.QuizSummaryDTO;
import com.quiz.model.Quiz;
import com.quiz.service.QuizImportService;
import com.quiz.service.QuizService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Quiz content management: list/read (filtered to what the requesting host
 * is allowed to see), manual creation, and bulk import from an uploaded
 * Excel (.xlsx/.xls) or CSV file. See QuizImportService for the expected
 * file format, and Quiz.publicQuiz / Quiz.owner for the visibility model.
 */
@RestController
@RequestMapping("/api/quizzes")
@RequiredArgsConstructor
public class QuizController {

    private final QuizService quizService;
    private final QuizImportService quizImportService;

    /** Only quizzes this user may see: public ones, the ownerless demo quiz, or their own private ones. */
    @GetMapping
    public List<QuizSummaryDTO> listQuizzes(@RequestParam Long userId) {
        return quizService.listVisibleTo(userId);
    }

    @GetMapping("/{id}")
    public Quiz getQuiz(@PathVariable Long id) {
        return quizService.getById(id);
    }

    /** Manual creation via the "Manual Entry" builder page. */
    @PostMapping
    public Quiz createQuiz(@Valid @RequestBody ManualQuizRequest req) {
        return quizService.createManual(req);
    }

    /**
     * Bulk import: upload a .xlsx/.xls/.csv file of questions, plus a title,
     * optional description, visibility, and owner as form fields.
     */
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> importQuiz(@RequestParam("file") MultipartFile file,
                                         @RequestParam("title") String title,
                                         @RequestParam(value = "description", required = false) String description,
                                         @RequestParam(value = "publicQuiz", defaultValue = "false") boolean publicQuiz,
                                         @RequestParam(value = "ownerUserId", required = false) Long ownerUserId) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No file was uploaded."));
        }
        try {
            Quiz quiz = quizImportService.parse(file, title, description, publicQuiz, ownerUserId);
            return ResponseEntity.ok(quizService.save(quiz));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (IOException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", "Could not read the file: " + ex.getMessage()));
        }
    }

    /** Downloadable .xlsx template showing the exact columns the importer expects. */
    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate() throws IOException {
        byte[] bytes = quizImportService.generateTemplate();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"quiz-import-template.xlsx\"")
                .body(bytes);
    }
}
