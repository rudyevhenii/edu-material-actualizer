package dev.rudyevhenii.edu_material_actualizer.utils;

import dev.rudyevhenii.edu_material_actualizer.core.util.GeneratorUtils;
import dev.rudyevhenii.edu_material_actualizer.document.domain.AggregatedBlock;
import dev.rudyevhenii.edu_material_actualizer.document.domain.Document;
import dev.rudyevhenii.edu_material_actualizer.document.service.DocumentParserService;
import dev.rudyevhenii.edu_material_actualizer.document.service.DocumentParserServiceImpl;
import lombok.SneakyThrows;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static dev.rudyevhenii.edu_material_actualizer.utils.DatasetGeneratorTest.TestResources.*;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = DatasetGeneratorTest.TestConfig.class)
public class DatasetGeneratorTest {

    @Autowired
    private DocumentParserService documentParserService;

    @Test
    void generateDatasets() {
        generateDatasets(RESOURCES_UA_PATH, DATASET_UA_PATH, "UA");
        generateDatasets(RESOURCES_EN_PATH, DATASET_EN_PATH, "EN");
    }

    @SneakyThrows
    private void generateDatasets(Path resourcePath, Path datasetPath, String language) {
        try (Stream<Path> pathStream = Files.list(resourcePath)) {
            pathStream
                    .filter(path -> !Files.exists(datasetPath.resolve(convertToCsvFileNameFormat(path))))
                    .forEach(path -> writeDatasetMaterial(path, datasetPath, language));
        }
    }

    @SneakyThrows
    private void writeDatasetMaterial(Path path, Path datasetPath, String language) {
        try (InputStream inputStream = Files.newInputStream(path)) {
            Document document = documentParserService.parseDocument(inputStream);
            writeDatasetToCsvFile(document, path, datasetPath, language);
        }
    }

    private void writeDatasetToCsvFile(Document document, Path path, Path datasetPath, String language) throws IOException {
        String csvName = convertToCsvFileNameFormat(path);
        Path filePath = datasetPath.resolve(csvName);
        CSVFormat csvFormat = CSVFormat.DEFAULT.builder()
                .setHeader("id", "text", "expected_label", "language")
                .get();

        try (FileWriter out = new FileWriter(filePath.toFile());
             CSVPrinter printer = new CSVPrinter(out, csvFormat)) {
            for (AggregatedBlock aggregatedBlock : document.getAggregatedBlocks()) {
                printer.printRecord(aggregatedBlock.getId(), aggregatedBlock.getAggregatedText(), false, language);
            }
        }
    }

    private String convertToCsvFileNameFormat(Path path) {
        String originalName = path.getFileName().toString();
        return originalName.substring(0, originalName.lastIndexOf(".")) + ".csv";
    }

    @Configuration
    static class TestConfig {

        @Bean
        public GeneratorUtils generatorUtils() {
            return new GeneratorUtils();
        }

        @Bean
        public DocumentParserService documentParserService(GeneratorUtils generatorUtils) {
            return new DocumentParserServiceImpl(generatorUtils, 500);
        }
    }

    static class TestResources {
        static final Path RESOURCES_UA_PATH = Path.of("src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets/ua/given");
        static final Path DATASET_UA_PATH = Path.of("src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets/ua/expected");

        static final Path RESOURCES_EN_PATH = Path.of("src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets/en/given");
        static final Path DATASET_EN_PATH = Path.of("src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets/en/expected");
    }
}
