package dev.rudyevhenii.edu_material_actualizer.document.service;

import dev.rudyevhenii.edu_material_actualizer.core.exceptions.DocumentProcessingException;
import dev.rudyevhenii.edu_material_actualizer.core.exceptions.InvalidDocumentFormatException;
import dev.rudyevhenii.edu_material_actualizer.core.util.GeneratorUtils;
import dev.rudyevhenii.edu_material_actualizer.document.domain.AggregatedBlock;
import dev.rudyevhenii.edu_material_actualizer.document.domain.Document;
import dev.rudyevhenii.edu_material_actualizer.document.domain.ParagraphChunk;
import dev.rudyevhenii.edu_material_actualizer.document.domain.TextChunk;
import jakarta.annotation.PostConstruct;
import org.apache.poi.ooxml.POIXMLException;
import org.apache.poi.openxml4j.exceptions.NotOfficeXmlFileException;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class DocumentParserServiceImpl implements DocumentParserService {

    private static final int MAX_FILE_COUNT = 10_000;
    private static final double MIN_INFLATE_RATIO = 0.001;

    private final GeneratorUtils generator;
    private final Integer charactersPerParagraph;

    public DocumentParserServiceImpl(GeneratorUtils generator,
                                     @Value("${app.document.parser.aggregated-text.characters-per-paragraph}") Integer charactersPerParagraph) {
        this.generator = generator;
        this.charactersPerParagraph = charactersPerParagraph;
    }

    @PostConstruct
    public void initPoiSecuritySettings() {
        ZipSecureFile.setMaxFileCount(MAX_FILE_COUNT);
        ZipSecureFile.setMinInflateRatio(MIN_INFLATE_RATIO);
    }

    @Override
    public Document parseDocument(InputStream inputStream) {
        try {
            XWPFDocument document = new XWPFDocument(inputStream);
            return Document.builder()
                    .id(generator.uuid())
                    .aggregatedBlocks(extractParagraphAggregatedText(document))
                    .document(document)
                    .build();
        } catch (NotOfficeXmlFileException | POIXMLException e) {
            throw new InvalidDocumentFormatException("File should be using modern format .docx");
        } catch (IOException e) {
            throw new DocumentProcessingException("Error while reading file: " + e.getMessage());
        }
    }

    private List<AggregatedBlock> extractParagraphAggregatedText(XWPFDocument document) {
        List<AggregatedBlock> aggregatedBlocks = new ArrayList<>();
        List<XWPFParagraph> allParagraphs = document.getParagraphs();

        if (allParagraphs.isEmpty()) {
            return aggregatedBlocks;
        }

        StringBuilder textBuilder = new StringBuilder();
        List<XWPFParagraph> paragraphs = new ArrayList<>();

        for (int i = 0; i < allParagraphs.size(); i++) {
            XWPFParagraph paragraph = allParagraphs.get(i);
            for (XWPFRun run : paragraph.getRuns()) {
                String text = run.getText(0);
                if (text != null) {
                    textBuilder.append(text);
                }
            }
            paragraphs.add(paragraph);

            boolean isLastParagraph = (i == allParagraphs.size() - 1);
            if (!isLastParagraph) {
                textBuilder.append(System.lineSeparator());
            }

            if (textBuilder.length() >= charactersPerParagraph || (isLastParagraph && !textBuilder.isEmpty())) {
                if (!textBuilder.toString().isBlank()) {
                    aggregatedBlocks.add(buildAggregatedBlock(textBuilder, paragraphs));
                }
                textBuilder.setLength(0);
                paragraphs.clear();
            }
        }
        return aggregatedBlocks;
    }

    private AggregatedBlock buildAggregatedBlock(StringBuilder textBuilder, List<XWPFParagraph> paragraphs) {
        String aggregatedText = textBuilder.toString().replaceAll("\\s", " ");
        return AggregatedBlock.builder()
                .id(generator.uuid())
                .aggregatedText(aggregatedText)
                .paragraphChunks(extractParagraphChunks(paragraphs))
                .build();
    }

    private List<ParagraphChunk> extractParagraphChunks(List<XWPFParagraph> paragraphs) {
        List<ParagraphChunk> paragraphChunks = new ArrayList<>();
        for (XWPFParagraph paragraph : paragraphs) {
            ParagraphChunk paragraphChunk = ParagraphChunk.builder()
                    .id(generator.uuid())
                    .textChunks(extractTextChunks(paragraph))
                    .paragraph(paragraph)
                    .build();
            paragraphChunks.add(paragraphChunk);
        }
        return paragraphChunks;
    }

    private List<TextChunk> extractTextChunks(XWPFParagraph paragraph) {
        if (CollectionUtils.isEmpty(paragraph.getRuns())) {
            return Collections.emptyList();
        }
        List<TextChunk> textChunks = new ArrayList<>();

        for (XWPFRun run : paragraph.getRuns()) {
            TextChunk textChunk = TextChunk.builder()
                    .id(generator.uuid())
                    .originalText(run.getText(0))
                    .run(run)
                    .build();
            textChunks.add(textChunk);
        }
        return textChunks;
    }
}
