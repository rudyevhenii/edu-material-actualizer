package dev.rudyevhenii.edu_material_actualizer.utils;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.Test;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

public class MarkedDatasetTest {

    private static final Path DATASETS_PATH = Path.of(
            "src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets"
    );

    private static final Path EXPECTED_UA_PATH = DATASETS_PATH.resolve("ua/expected");
    private static final Path MARKED_UA_PATH = DATASETS_PATH.resolve("ua/marked");
    private static final Path LABELED_UA_PATH = DATASETS_PATH.resolve("ua/labeled");

    private static final Path EXPECTED_EN_PATH = DATASETS_PATH.resolve("en/expected");
    private static final Path MARKED_EN_PATH = DATASETS_PATH.resolve("en/marked");
    private static final Path LABELED_EN_PATH = DATASETS_PATH.resolve("en/labeled");

    private static final List<String> EXPECTED_HEADERS =
            List.of("id", "text", "expected_label", "language");

    private static final List<String> MARKED_HEADERS = List.of("id", "expected_label");

    private static final CSVFormat CSV_READ_FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .get();

    private static final CSVFormat CSV_OUTPUT_FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader("id", "text", "expected_label", "language")
            .get();

    @Test
    void generateLabeledDatasets() throws IOException {
        mergeDatasets(EXPECTED_UA_PATH, MARKED_UA_PATH, LABELED_UA_PATH);
        mergeDatasets(EXPECTED_EN_PATH, MARKED_EN_PATH, LABELED_EN_PATH);
    }

    private void mergeDatasets(Path expectedDirectory, Path markedDirectory, Path labeledDirectory)
            throws IOException {

        if (!Files.isDirectory(markedDirectory)) {
            System.out.println("Skipping: marked directory does not exist: " + markedDirectory);
            return;
        }

        List<Path> markedFiles = listCsvFiles(markedDirectory);

        if (markedFiles.isEmpty()) {
            System.out.println("Skipping: no marked CSV files found in: " + markedDirectory);
            return;
        }

        if (!Files.isDirectory(expectedDirectory)) {
            throw new IOException("Expected directory does not exist: " + expectedDirectory);
        }

        Files.createDirectories(labeledDirectory);

        for (Path markedFile : markedFiles) {
            String fileName = markedFile.getFileName().toString();
            Path expectedFile = expectedDirectory.resolve(fileName);

            if (!Files.isRegularFile(expectedFile)) {
                throw new IllegalStateException(
                        "Corresponding expected CSV file does not exist: " + expectedFile
                );
            }

            Path labeledFile = labeledDirectory.resolve(fileName);

            if (Files.exists(labeledFile)) {
                if (!Files.isRegularFile(labeledFile)) {
                    throw new IllegalStateException(
                            "Labeled output path is not a regular file: " + labeledFile
                    );
                }

                System.out.println("Skipping already processed dataset: " + fileName);
                continue;
            }

            MergeSummary summary = mergeDataset(expectedFile, markedFile, labeledFile);
            printSummary(fileName, summary);
        }
    }

    private MergeSummary mergeDataset(Path expectedFile, Path markedFile, Path labeledFile)
            throws IOException {

        Map<String, Boolean> markedLabels = readMarkedLabels(markedFile);

        if (markedLabels.isEmpty()) {
            throw new IllegalStateException("Marked dataset is empty: " + markedFile);
        }

        Path tempFile = Files.createTempFile(
                labeledFile.getParent(),
                labeledFile.getFileName().toString(),
                ".tmp"
        );

        try {
            MergeSummary summary = writeLabeledDataset(expectedFile, markedLabels, tempFile);
            moveToDestination(tempFile, labeledFile);
            return summary;
        } catch (IOException | RuntimeException exception) {
            try {
                Files.deleteIfExists(tempFile);
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }

            throw exception;
        }
    }

    private MergeSummary writeLabeledDataset(
            Path expectedFile,
            Map<String, Boolean> markedLabels,
            Path tempFile
    ) throws IOException {

        Set<String> expectedIds = new HashSet<>();

        int sourceCount = 0;
        int selectedCount = 0;
        int excludedCount = 0;
        int unmatchedMarkedCount = 0;
        int trueCount = 0;
        int falseCount = 0;

        try (
                Reader reader = Files.newBufferedReader(expectedFile, StandardCharsets.UTF_8);
                CSVParser parser = CSVParser.parse(reader, CSV_READ_FORMAT);
                BufferedWriter writer = Files.newBufferedWriter(
                        tempFile,
                        StandardCharsets.UTF_8,
                        StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE
                );
                CSVPrinter printer = new CSVPrinter(writer, CSV_OUTPUT_FORMAT)
        ) {
            validateHeaders(parser, EXPECTED_HEADERS, expectedFile);

            for (CSVRecord record : parser) {
                sourceCount++;

                String id = record.get("id");

                if (id.isBlank()) {
                    throw new IllegalStateException("Empty ID in expected file: " + expectedFile);
                }

                if (!expectedIds.add(id)) {
                    throw new IllegalStateException("Duplicate ID in expected file: " + id);
                }

                if (!markedLabels.containsKey(id)) {
                    excludedCount++;
                    continue;
                }

                boolean label = markedLabels.get(id);

                printer.printRecord(id, record.get("text"), label, record.get("language"));
                selectedCount++;

                if (label) {
                    trueCount++;
                } else {
                    falseCount++;
                }
            }
        }

        for (String markedId : markedLabels.keySet()) {
            if (!expectedIds.contains(markedId)) {
                unmatchedMarkedCount++;
            }
        }

        return new MergeSummary(
                sourceCount,
                selectedCount,
                excludedCount,
                unmatchedMarkedCount,
                trueCount,
                falseCount
        );
    }

    private Map<String, Boolean> readMarkedLabels(Path markedFile) throws IOException {
        Map<String, Boolean> labels = new LinkedHashMap<>();

        try (
                Reader reader = Files.newBufferedReader(markedFile, StandardCharsets.UTF_8);
                CSVParser parser = CSVParser.parse(reader, CSV_READ_FORMAT)
        ) {
            validateHeaders(parser, MARKED_HEADERS, markedFile);

            for (CSVRecord record : parser) {
                String id = record.get("id");
                String label = record.get("expected_label");

                if (id.isBlank()) {
                    throw new IllegalStateException("Empty ID in marked file: " + markedFile);
                }

                if (!"true".equals(label) && !"false".equals(label)) {
                    throw new IllegalStateException("Invalid label for ID " + id + ": " + label);
                }

                if (labels.containsKey(id)) {
                    throw new IllegalStateException("Duplicate ID in marked file: " + id);
                }

                labels.put(id, Boolean.parseBoolean(label));
            }
        }

        return labels;
    }

    private void validateHeaders(CSVParser parser, List<String> expectedHeaders, Path file) {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(parser.getHeaderMap().entrySet());

        entries.sort(Map.Entry.comparingByValue());

        List<String> actualHeaders = entries.stream()
                .map(Map.Entry::getKey)
                .toList();

        if (!expectedHeaders.equals(actualHeaders)) {
            throw new IllegalStateException(
                    "Unexpected CSV headers in " + file
                            + ". Expected: " + expectedHeaders
                            + ", actual: " + actualHeaders
            );
        }
    }

    private List<Path> listCsvFiles(Path directory) throws IOException {
        try (Stream<Path> paths = Files.list(directory)) {
            return paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)
                            .endsWith(".csv"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        }
    }

    private void moveToDestination(Path source, Path destination) throws IOException {
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, destination);
        }
    }

    private void printSummary(String fileName, MergeSummary summary) {
        double truePercentage = percentage(summary.trueCount(), summary.selectedCount());
        double falsePercentage = percentage(summary.falseCount(), summary.selectedCount());

        System.out.printf(
                """

                Dataset: %s
                Source records: %d
                Selected records: %d
                Excluded records (not in marked): %d
                Skipped IDs (not in expected): %d
                True: %d (%.2f%%)
                False: %d (%.2f%%)
                """,
                fileName,
                summary.sourceCount(),
                summary.selectedCount(),
                summary.excludedCount(),
                summary.unmatchedMarkedCount(),
                summary.trueCount(),
                truePercentage,
                summary.falseCount(),
                falsePercentage
        );
    }

    private double percentage(int count, int total) {
        return total == 0 ? 0.0 : count * 100.0 / total;
    }

    private record MergeSummary(
            int sourceCount,
            int selectedCount,
            int excludedCount,
            int unmatchedMarkedCount,
            int trueCount,
            int falseCount
    ) {}
}
