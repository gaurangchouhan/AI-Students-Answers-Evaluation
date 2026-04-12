package com.aes.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.RandomAccessReadBufferedFile;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * PDFService — extracts content from ALL pages for AI evaluation.
 *
 * FIXED STRATEGY (based on real console logs):
 *
 *   Strategy 1: PDFBox digital text (typed PDFs only)
 *     → Works perfectly for computer-typed PDFs
 *     → Returns clean text if 200+ meaningful characters found
 *
 *   Strategy 2: Vision AI images (handwritten PDFs) ← DIRECT, NO OCR
 *     → Tesseract OCR is REMOVED — it garbles handwriting
 *     → Renders all pages as JPEG images
 *     → Sends directly to Groq Vision AI which reads handwriting perfectly
 *
 * Why OCR removed:
 *   Console showed: OCR text = 61 chars → "NOT ATTEMPTED" for all questions
 *   Console showed: OCR text = 185 chars → "_aystemabtt = wsay af- eeganta/ry"
 *   Tesseract simply cannot read cursive/handwritten text reliably.
 *   Groq Vision AI CAN read it — just like ChatGPT reads images.
 */
public class PDFService {

    // Minimum chars for typed text to be considered usable
    // Set high (200) so borderline OCR garbage doesn't pass through
    private static final int   MIN_TYPED_CHARS = 200;
    private static final float RENDER_DPI      = 200f;  // good quality, manageable size
    private static final int   MAX_WIDTH       = 1400;  // resize wider images

    /**
     * Main entry point — auto-detects PDF type, handles ALL pages.
     *
     * Returns:
     *   - Plain text string  → for typed PDFs (Strategy 1)
     *   - "MULTIPAGE_IMAGES:<b64_1>|||<b64_2>..."  → for handwritten PDFs (Strategy 2)
     */
    public String extractText(File pdfFile) throws IOException {
        System.out.println("[PDFService] Processing: " + pdfFile.getName()
            + " (" + (pdfFile.length() / 1024) + " KB)");

        try (PDDocument document = Loader.loadPDF(new RandomAccessReadBufferedFile(pdfFile))) {
            int pages = document.getNumberOfPages();
            System.out.println("[PDFService] Pages: " + pages);

            // Strategy 1: Digital text extraction (only for truly typed PDFs)
            String digitalText = extractAllPagesText(document);
            if (isGoodTypedText(digitalText)) {
                System.out.println("[PDFService] Typed PDF detected — using digital text ("
                    + digitalText.length() + " chars)");
                return digitalText;
            }

            // Strategy 2: Vision AI — convert ALL pages to JPEG images
            // This works for handwritten, scanned, printed, mixed content
            System.out.println("[PDFService] Handwritten/scanned PDF — sending images to Vision AI...");
            return renderAllPagesAsImages(document, pages);
        }
    }

    // ── STRATEGY 1: Digital text extraction ──────────────────────────

    private String extractAllPagesText(PDDocument document) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(1);
        stripper.setEndPage(document.getNumberOfPages());
        stripper.setSortByPosition(true);
        return stripper.getText(document).trim();
    }

    /**
     * Only accept digital text if:
     * - At least 200 real (non-whitespace) characters
     * - This filters out PDFs with just a name/header but handwritten body
     */
    private boolean isGoodTypedText(String text) {
        if (text == null || text.isBlank()) return false;
        long realChars = text.chars()
            .filter(c -> !Character.isWhitespace(c))
            .count();
        boolean good = realChars >= MIN_TYPED_CHARS;
        System.out.println("[PDFService] Digital text check: " + realChars
            + " real chars → " + (good ? "PASS (typed PDF)" : "FAIL (handwritten)"));
        return good;
    }

    // ── STRATEGY 2: All pages as JPEG images for Vision AI ───────────

    /**
     * Renders every page to a compressed JPEG.
     * JPEG is used (not PNG) because:
     *   - 5-10x smaller than PNG for photographs/scans
     *   - Vision AI reads it perfectly
     *   - Avoids Groq payload size limits
     */
    private String renderAllPagesAsImages(PDDocument document, int totalPages) throws IOException {
        PDFRenderer  renderer = new PDFRenderer(document);
        List<String> b64Pages = new ArrayList<>();

        for (int p = 0; p < totalPages; p++) {
            System.out.printf("[PDFService] Rendering page %d/%d at %.0f DPI...%n",
                p + 1, totalPages, RENDER_DPI);

            // Render as RGB (needed for JPEG)
            BufferedImage img = renderer.renderImageWithDPI(p, RENDER_DPI, ImageType.RGB);

            // Resize if too wide (saves bandwidth, Vision AI still reads fine)
            img = resizeIfNeeded(img);

            // Convert to JPEG with good quality
            BufferedImage jpegImg = toJpeg(img);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(jpegImg, "JPEG", baos);

            byte[] bytes = baos.toByteArray();
            System.out.printf("[PDFService] Page %d: %d KB (JPEG)%n", p + 1, bytes.length / 1024);

            b64Pages.add(Base64.getEncoder().encodeToString(bytes));
        }

        System.out.println("[PDFService] Done — " + b64Pages.size() + " pages ready for Vision AI");
        return "MULTIPAGE_IMAGES:" + String.join("|||", b64Pages);
    }

    /** Ensures image has no alpha channel (JPEG doesn't support transparency). */
    private BufferedImage toJpeg(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_3BYTE_BGR) return src;
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(),
            BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = rgb.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, src.getWidth(), src.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return rgb;
    }

    /** Scales down if wider than MAX_WIDTH — preserves aspect ratio. */
    private BufferedImage resizeIfNeeded(BufferedImage img) {
        if (img.getWidth() <= MAX_WIDTH) return img;
        int newH = (int) ((double) img.getHeight() / img.getWidth() * MAX_WIDTH);
        BufferedImage out = new BufferedImage(MAX_WIDTH, newH, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
            RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, MAX_WIDTH, newH);
        g.drawImage(img, 0, 0, MAX_WIDTH, newH, null);
        g.dispose();
        return out;
    }
}
