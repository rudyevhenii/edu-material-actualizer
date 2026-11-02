package dev.rudyevhenii.edu_material_actualizer.systemone;

import dev.rudyevhenii.edu_material_actualizer.document.domain.AggregatedBlock;
import dev.rudyevhenii.edu_material_actualizer.document.domain.Document;
import lombok.SneakyThrows;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static dev.rudyevhenii.edu_material_actualizer.systemone.SystemOneBenchmarkQualityTest.TestResource.*;

@SpringBootTest
@ActiveProfiles("test")
public class SystemOneBenchmarkQualityTest {

    @Autowired
    private SystemOneClient systemOneClient;

    @Value("${app.system-one.type}")
    private SystemOneType systemOneType;

    @Test
    void generateSystemOneDecisionLabels() {
        generateDecisionLabelsForDataSets(SOURCE_UA_PATH, TARGET_UA_PATH, "UA");
        generateDecisionLabelsForDataSets(SOURCE_EN_PATH, TARGET_EN_PATH,"EN");
    }

    @SneakyThrows
    void generateDecisionLabelsForDataSets(Path sourcePath, Path targetPath, String language) {
        try (Stream<Path> pathStream = Files.list(sourcePath)) {
            pathStream
                    .filter(filePath -> !Files.exists(convertToTargetPath(filePath, targetPath)))
                    .forEach(filePath -> readDataSet(filePath, targetPath, language));
        }
    }

    @SneakyThrows
    private void readDataSet(Path sourcePath, Path targetPath, String language) {
        CSVFormat csvFormat = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .get();

        try (Reader reader = new BufferedReader(new FileReader(sourcePath.toFile(), StandardCharsets.UTF_8));
             CSVParser csvParser = new CSVParser(reader, csvFormat)) {
            List<AggregatedBlock> aggregatedBlocks = new ArrayList<>();
            for (CSVRecord csvRecord : csvParser) {
                String id = csvRecord.get("id");
                String text = csvRecord.get("text");

                AggregatedBlock aggregatedBlock = buildAggregatorBlock(id, text);
                aggregatedBlocks.add(aggregatedBlock);
            }
            Document document = buildDocument(aggregatedBlocks);
            systemOneClient.doActualizationCheck(document);
            writeDatasetToCsvFile(document, sourcePath, targetPath, language);
        }
    }

    private void writeDatasetToCsvFile(Document document, Path sourcePath, Path targetPath, String language) throws IOException {
        Path filePath = convertToTargetPath(sourcePath, targetPath);
        CSVFormat csvFormat = CSVFormat.DEFAULT.builder()
                .setHeader("id", "text", "predicted_label", "model", "language")
                .get();

        try (FileWriter out = new FileWriter(filePath.toFile());
             CSVPrinter printer = new CSVPrinter(out, csvFormat)) {
            for (AggregatedBlock block : document.getAggregatedBlocks()) {
                printer.printRecord(block.getId(), block.getAggregatedText(),
                        block.isRequiredActualization(), resolveModelName(), language);
            }
        }
    }

    private Path convertToTargetPath(Path sourcePath, Path targetPath) {
        return targetPath.resolve(resolveModelName()).resolve(sourcePath.getFileName());
    }

    private String resolveModelName() {
        return systemOneClient.getModel().split("[:-]")[0];
    }

    static class TestResource {
        public static final Path SOURCE_UA_PATH = Path.of("src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets/ua/expected");
        public static final Path TARGET_UA_PATH = Path.of("src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets/ua/result");

        public static final Path SOURCE_EN_PATH = Path.of("src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets/en/expected");
        public static final Path TARGET_EN_PATH = Path.of("src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets/en/result");

        public static Document buildDocument(List<AggregatedBlock> aggregatedBlocks) {
            return Document.builder()
                    .id(UUID.randomUUID())
                    .aggregatedBlocks(aggregatedBlocks)
                    .build();
        }

        public static AggregatedBlock buildAggregatorBlock(String id, String text) {
            return AggregatedBlock.builder()
                    .id(UUID.fromString(id))
                    .aggregatedText(text)
                    .build();
        }
    }
}
