package com.quiz.service;

import com.quiz.model.Question;
import com.quiz.model.Quiz;
import com.quiz.model.User;
import com.quiz.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bulk quiz-question import from a spreadsheet.
 *
 * Expected columns (header row required, order fixed):
 *   Question | Option A | Option B | Option C | Option D | Correct Option | Points | Time Limit (s)
 *
 * "Correct Option" accepts A/B/C/D (case-insensitive) or 1-4.
 * "Points" and "Time Limit (s)" are optional — sensible defaults are used
 * when a cell is blank, so a minimal file only needs the first 6 columns.
 */
@Service
@RequiredArgsConstructor
public class QuizImportService {

    private final UserRepository userRepository;

    private static final int DEFAULT_POINTS = 100;
    private static final int DEFAULT_TIME_LIMIT_SECONDS = 20;
    private static final String[] TEMPLATE_HEADERS = {
            "Question", "Option A", "Option B", "Option C", "Option D",
            "Correct Option (A-D)", "Points", "Time Limit (s)"
    };

    /** Dispatches to the right parser based on file extension, builds an unsaved Quiz ready to persist. */
    public Quiz parse(MultipartFile file, String quizTitle, String description, boolean publicQuiz, Long ownerUserId) throws IOException {
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        List<Question> questions;

        if (filename.endsWith(".xlsx") || filename.endsWith(".xls")) {
            questions = parseExcel(file.getInputStream());
        } else if (filename.endsWith(".csv")) {
            questions = parseCsv(file.getInputStream());
        } else {
            throw new IllegalArgumentException("Unsupported file type. Please upload a .xlsx, .xls, or .csv file.");
        }

        if (questions.isEmpty()) {
            throw new IllegalArgumentException("No valid questions found in the file. Check it matches the template format.");
        }

        User owner = ownerUserId == null ? null : userRepository.findById(ownerUserId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + ownerUserId));

        Quiz quiz = Quiz.builder().title(quizTitle).description(description).publicQuiz(publicQuiz).owner(owner).build();
        for (Question q : questions) {
            q.setQuiz(quiz);
            quiz.getQuestions().add(q);
        }
        return quiz;
    }

    private List<Question> parseExcel(InputStream inputStream) throws IOException {
        List<Question> questions = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            int order = 0;

            for (int rowIdx = 1; rowIdx <= sheet.getLastRowNum(); rowIdx++) { // skip header row 0
                Row row = sheet.getRow(rowIdx);
                if (row == null) continue;
                String text = cell(formatter, row, 0);
                if (text.isBlank()) continue; // skip blank rows

                Question q = buildQuestion(
                        text,
                        cell(formatter, row, 1), cell(formatter, row, 2),
                        cell(formatter, row, 3), cell(formatter, row, 4),
                        cell(formatter, row, 5), cell(formatter, row, 6), cell(formatter, row, 7),
                        order++);
                questions.add(q);
            }
        }
        return questions;
    }

    private List<Question> parseCsv(InputStream inputStream) throws IOException {
        List<Question> questions = new ArrayList<>();
        List<String> lines = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        int order = 0;

        for (int i = 1; i < lines.size(); i++) { // skip header row 0
            String line = lines.get(i).trim();
            if (line.isEmpty()) continue;
            String[] cols = splitCsvLine(line);
            if (cols.length < 6 || cols[0].isBlank()) continue;

            Question q = buildQuestion(
                    cols[0], cols[1], cols[2], cols[3], cols[4], cols[5],
                    cols.length > 6 ? cols[6] : "", cols.length > 7 ? cols[7] : "",
                    order++);
            questions.add(q);
        }
        return questions;
    }

    /** Minimal CSV split that respects double-quoted fields containing commas. */
    private String[] splitCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (char c : line.toCharArray()) {
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                fields.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields.add(current.toString().trim());
        return fields.toArray(new String[0]);
    }

    private Question buildQuestion(String text, String optionA, String optionB, String optionC, String optionD,
                                    String correctRaw, String pointsRaw, String timeLimitRaw, int order) {
        int correctIndex = parseCorrectOption(correctRaw);
        int points = parseIntOrDefault(pointsRaw, DEFAULT_POINTS);
        int timeLimit = parseIntOrDefault(timeLimitRaw, DEFAULT_TIME_LIMIT_SECONDS);

        return Question.builder()
                .text(text.trim())
                .optionA(optionA.trim()).optionB(optionB.trim())
                .optionC(optionC.trim()).optionD(optionD.trim())
                .correctOption(correctIndex)
                .points(points)
                .timeLimitSeconds(timeLimit)
                .questionOrder(order)
                .build();
    }

    private int parseCorrectOption(String raw) {
        String v = raw.trim().toUpperCase(Locale.ROOT);
        switch (v) {
            case "A": case "1": return 0;
            case "B": case "2": return 1;
            case "C": case "3": return 2;
            case "D": case "4": return 3;
            default:
                throw new IllegalArgumentException(
                        "Invalid 'Correct Option' value: \"" + raw + "\". Use A, B, C, D (or 1-4).");
        }
    }

    private int parseIntOrDefault(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Math.round(Float.parseFloat(raw.trim())); // handles cells Excel stores as "20.0"
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String cell(DataFormatter formatter, Row row, int idx) {
        Cell c = row.getCell(idx);
        return c == null ? "" : formatter.formatCellValue(c).trim();
    }

    /** Generates a ready-to-fill .xlsx template with headers and one example row. */
    public byte[] generateTemplate() throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Questions");

            CellStyle headerStyle = workbook.createCellStyle();
            Font boldFont = workbook.createFont();
            boldFont.setBold(true);
            headerStyle.setFont(boldFont);

            Row header = sheet.createRow(0);
            for (int i = 0; i < TEMPLATE_HEADERS.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(TEMPLATE_HEADERS[i]);
                c.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, 22 * 256);
            }

            Row example = sheet.createRow(1);
            String[] exampleValues = {
                    "What is the capital of Japan?", "Seoul", "Tokyo", "Beijing", "Bangkok", "B", "100", "20"
            };
            for (int i = 0; i < exampleValues.length; i++) {
                example.createCell(i).setCellValue(exampleValues[i]);
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }
}
