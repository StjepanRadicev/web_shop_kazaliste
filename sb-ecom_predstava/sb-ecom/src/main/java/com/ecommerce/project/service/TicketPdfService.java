package com.ecommerce.project.service;

import com.ecommerce.project.payload.OrderDTO;
import com.ecommerce.project.payload.OrderItemDTO;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import java.math.BigDecimal;

import java.text.NumberFormat;

import java.time.format.DateTimeFormatter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


@Service
public class TicketPdfService {

    private static final Color DARK =
            Color.decode("#1e293b");

    private static final Color TEXT =
            Color.decode("#0f172a");

    private static final Color MUTED =
            Color.decode("#64748b");

    private static final Color BORDER =
            Color.decode("#e2e8f0");

    private static final Color LIGHT =
            Color.decode("#f1f5f9");

    private static final Color WHITE =
            Color.WHITE;


    private static final float PAGE_WIDTH =
            PDRectangle.A5.getHeight();

    private static final float PAGE_HEIGHT =
            PDRectangle.A5.getWidth();


    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy.");

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm");


    public byte[] generateTickets(
            OrderDTO order,
            Long performanceId
    ) {

        // Grupiranje ulaznica prema izvedbi
        Map<Long, List<OrderItemDTO>> performances =
                new LinkedHashMap<>();

        for (OrderItemDTO item : order.getOrderItems()) {

            // Ako se traži samo jedna izvedba
            if (performanceId != null &&
                    !performanceId.equals(
                            item.getPerformanceId()
                    )) {

                continue;
            }

            performances
                    .computeIfAbsent(
                            item.getPerformanceId(),
                            id -> new ArrayList<>()
                    )
                    .add(item);
        }


        if (performances.isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Nema pronađenih ulaznica."
            );
        }


        try (
                PDDocument document = new PDDocument();

                ByteArrayOutputStream output =
                        new ByteArrayOutputStream();

                InputStream regularStream =
                        new ClassPathResource(
                                "fonts/NotoSans-Regular.ttf"
                        ).getInputStream();

                InputStream boldStream =
                        new ClassPathResource(
                                "fonts/NotoSans-Bold.ttf"
                        ).getInputStream()
        ) {

            PDFont regularFont =
                    PDType0Font.load(
                            document,
                            regularStream
                    );

            PDFont boldFont =
                    PDType0Font.load(
                            document,
                            boldStream
                    );


            // Jedna skupna ulaznica za svaku izvedbu
            for (Map.Entry<Long, List<OrderItemDTO>> entry
                    : performances.entrySet()) {

                createTicket(
                        document,
                        regularFont,
                        boldFont,
                        order.getOrderId(),
                        entry.getKey(),
                        entry.getValue()
                );
            }


            document.getDocumentInformation()
                    .setTitle(
                            "Ulaznice - kupnja " +
                                    order.getOrderId()
                    );

            document.save(output);

            return output.toByteArray();

        } catch (IOException | WriterException e) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Generiranje PDF ulaznica nije uspjelo.",
                    e
            );
        }
    }


    private void createTicket(
            PDDocument document,
            PDFont regularFont,
            PDFont boldFont,
            Long orderId,
            Long performanceId,
            List<OrderItemDTO> tickets

    ) throws IOException, WriterException {

        OrderItemDTO first = tickets.get(0);


        String ticketCode =
                "TKT-" + orderId + "-" + performanceId;


        BigDecimal totalAmount = tickets.stream()

                .map(item ->
                        BigDecimal.valueOf(
                                item.getOrderedPerformancePrice()
                        )
                )

                .reduce(
                        BigDecimal.ZERO,
                        BigDecimal::add
                );


        // Priprema svih sjedala izvedbe
        List<String> seatLines =
                buildSeatLines(tickets);

        List<String> wrappedSeatLines =
                new ArrayList<>();

        for (String line : seatLines) {

            wrappedSeatLines.addAll(
                    wrapText(
                            regularFont,
                            line,
                            11,
                            355
                    )
            );
        }


        // Broj redaka koji stanu na jednu A5 stranicu.
        // Nastavak se koristi samo kod velikih kupnji.
        int maxLinesPerPage = 9;

        int pageCount = Math.max(
                1,
                (wrappedSeatLines.size()
                        + maxLinesPerPage - 1)
                        / maxLinesPerPage
        );


        PDImageXObject qrImage =
                createQrImage(
                        document,
                        ticketCode
                );


        for (int pageIndex = 0;
             pageIndex < pageCount;
             pageIndex++) {

            PDPage page = new PDPage(
                    new PDRectangle(
                            PAGE_WIDTH,
                            PAGE_HEIGHT
                    )
            );

            document.addPage(page);


            try (
                    PDPageContentStream content =
                            new PDPageContentStream(
                                    document,
                                    page
                            )
            ) {

                float rightPanelWidth = 180;

                float rightPanelX =
                        PAGE_WIDTH - rightPanelWidth;


                // Pozadina
                drawRectangle(
                        content,
                        0,
                        0,
                        PAGE_WIDTH,
                        PAGE_HEIGHT,
                        WHITE
                );


                // Desni tamni panel
                drawRectangle(
                        content,
                        rightPanelX,
                        0,
                        rightPanelWidth,
                        PAGE_HEIGHT,
                        DARK
                );


                // Naziv kazališta
                drawText(
                        content,
                        boldFont,
                        15,
                        "KAZALIŠTE",
                        25,
                        PAGE_HEIGHT - 32,
                        DARK
                );


                drawText(
                        content,
                        regularFont,
                        9,
                        "ELEKTRONIČKA ULAZNICA",
                        25,
                        PAGE_HEIGHT - 50,
                        MUTED
                );


                // Razdjelna linija
                drawRectangle(
                        content,
                        25,
                        PAGE_HEIGHT - 63,
                        365,
                        1,
                        BORDER
                );


                // Naziv predstave
                drawFittedText(
                        content,
                        boldFont,
                        27,
                        first.getPerformanceName(),
                        25,
                        PAGE_HEIGHT - 98,
                        365,
                        TEXT
                );


                // Datum i vrijeme
                String dateTime =
                        first.getPerformanceDateTime()
                                .format(DATE_FORMAT)
                                + "  |  "
                                + first.getPerformanceDateTime()
                                .format(TIME_FORMAT);


                drawText(
                        content,
                        boldFont,
                        13,
                        dateTime,
                        25,
                        PAGE_HEIGHT - 126,
                        TEXT
                );


                // Dvorana
                drawFittedText(
                        content,
                        regularFont,
                        12,
                        first.getHallName(),
                        25,
                        PAGE_HEIGHT - 147,
                        365,
                        MUTED
                );


                drawRectangle(
                        content,
                        25,
                        PAGE_HEIGHT - 161,
                        365,
                        1,
                        BORDER
                );


                // Zaglavlje kupljenih sjedala
                drawText(
                        content,
                        boldFont,
                        11,
                        "KUPLJENA SJEDALA",
                        25,
                        PAGE_HEIGHT - 185,
                        DARK
                );


                int from = pageIndex * maxLinesPerPage;

                int to = Math.min(
                        from + maxLinesPerPage,
                        wrappedSeatLines.size()
                );


                float seatY = PAGE_HEIGHT - 209;


                // Popis svih sjedala
                for (int i = from; i < to; i++) {

                    drawText(
                            content,
                            regularFont,
                            11,
                            wrappedSeatLines.get(i),
                            25,
                            seatY,
                            TEXT
                    );

                    seatY -= 17;
                }


                // Podaci kupnje
                drawText(
                        content,
                        regularFont,
                        9,
                        "Broj kupnje: " + orderId,
                        25,
                        48,
                        MUTED
                );


                if (pageCount > 1) {

                    drawText(
                            content,
                            regularFont,
                            9,
                            "Nastavak " +
                                    (pageIndex + 1) +
                                    "/" + pageCount,
                            25,
                            34,
                            MUTED
                    );
                }


                drawFittedText(
                        content,
                        regularFont,
                        8,
                        "Predočite ulaznicu prilikom ulaska u dvoranu.",
                        25,
                        17,
                        365,
                        MUTED
                );


                // DESNI PANEL

                drawCenteredText(
                        content,
                        regularFont,
                        10,
                        "BROJ OSOBA",
                        rightPanelX,
                        rightPanelWidth,
                        PAGE_HEIGHT - 40,
                        WHITE
                );


                drawCenteredText(
                        content,
                        boldFont,
                        32,
                        String.valueOf(tickets.size()),
                        rightPanelX,
                        rightPanelWidth,
                        PAGE_HEIGHT - 82,
                        WHITE
                );


                // QR kod
                float qrSize = 124;

                float qrX =
                        rightPanelX +
                                (rightPanelWidth - qrSize) / 2;


                drawRectangle(
                        content,
                        qrX - 5,
                        190,
                        qrSize + 10,
                        qrSize + 10,
                        WHITE
                );


                content.drawImage(
                        qrImage,
                        qrX,
                        195,
                        qrSize,
                        qrSize
                );


                // Identifikator ulaznice
                drawCenteredText(
                        content,
                        boldFont,
                        9,
                        ticketCode,
                        rightPanelX,
                        rightPanelWidth,
                        170,
                        WHITE
                );


                drawRectangle(
                        content,
                        rightPanelX + 20,
                        145,
                        rightPanelWidth - 40,
                        1,
                        MUTED
                );


                drawCenteredText(
                        content,
                        regularFont,
                        10,
                        "UKUPNO PLAĆENO",
                        rightPanelX,
                        rightPanelWidth,
                        119,
                        WHITE
                );


                drawCenteredText(
                        content,
                        boldFont,
                        23,
                        formatCurrency(totalAmount),
                        rightPanelX,
                        rightPanelWidth,
                        86,
                        WHITE
                );


                drawCenteredText(
                        content,
                        regularFont,
                        9,
                        "Vrijedi za navedena sjedala",
                        rightPanelX,
                        rightPanelWidth,
                        35,
                        WHITE
                );
            }
        }
    }


    // Grupiranje sjedala prema sektoru i redu
    private List<String> buildSeatLines(
            List<OrderItemDTO> tickets
    ) {

        record SeatGroup(
                String section,
                String row
        ) {}


        Map<SeatGroup, List<Integer>> groupedSeats =
                new LinkedHashMap<>();


        List<OrderItemDTO> sortedTickets = tickets.stream()

                .sorted(
                        Comparator

                                .comparing(
                                        (OrderItemDTO item) ->
                                                item.getSection() == null
                                                        ? ""
                                                        : item.getSection()
                                )

                                .thenComparing(
                                        OrderItemDTO::getRowLabel
                                )

                                .thenComparing(
                                        OrderItemDTO::getSeatNumber
                                )
                )

                .toList();


        for (OrderItemDTO ticket : sortedTickets) {

            SeatGroup group = new SeatGroup(
                    ticket.getSection(),
                    ticket.getRowLabel()
            );

            groupedSeats
                    .computeIfAbsent(
                            group,
                            key -> new ArrayList<>()
                    )
                    .add(ticket.getSeatNumber());
        }


        List<String> lines = new ArrayList<>();


        for (Map.Entry<SeatGroup, List<Integer>> entry
                : groupedSeats.entrySet()) {

            SeatGroup group = entry.getKey();

            String seatNumbers = String.join(
                    ", ",
                    entry.getValue()
                            .stream()
                            .map(String::valueOf)
                            .toList()
            );


            String section =
                    group.section() == null ||
                            group.section().isBlank()

                            ? ""

                            : group.section() + " | ";


            lines.add(
                    section +
                            "Red " + group.row() +
                            " | Sjedala: " + seatNumbers
            );
        }

        return lines;
    }


    // Generiranje QR koda
    private PDImageXObject createQrImage(
            PDDocument document,
            String ticketCode

    ) throws WriterException, IOException {

        QRCodeWriter writer =
                new QRCodeWriter();

        BitMatrix matrix = writer.encode(
                ticketCode,
                BarcodeFormat.QR_CODE,
                300,
                300
        );

        BufferedImage image =
                MatrixToImageWriter.toBufferedImage(
                        matrix
                );

        return LosslessFactory.createFromImage(
                document,
                image
        );
    }


    private String formatCurrency(
            BigDecimal amount
    ) {

        return NumberFormat

                .getCurrencyInstance(
                        Locale.forLanguageTag("hr-HR")
                )

                .format(amount);
    }


    // Pomoćna metoda za crtanje pravokutnika
    private void drawRectangle(
            PDPageContentStream content,
            float x,
            float y,
            float width,
            float height,
            Color color

    ) throws IOException {

        content.setNonStrokingColor(color);

        content.addRect(
                x,
                y,
                width,
                height
        );

        content.fill();
    }


    // Ispis teksta
    private void drawText(
            PDPageContentStream content,
            PDFont font,
            float fontSize,
            String text,
            float x,
            float y,
            Color color

    ) throws IOException {

        content.beginText();

        content.setFont(font, fontSize);

        content.setNonStrokingColor(color);

        content.newLineAtOffset(x, y);

        content.showText(
                text == null
                        ? ""
                        : text
        );

        content.endText();
    }


    // Prilagođavanje veličine fonta dostupnoj širini
    private void drawFittedText(
            PDPageContentStream content,
            PDFont font,
            float fontSize,
            String text,
            float x,
            float y,
            float maxWidth,
            Color color

    ) throws IOException {

        String value =
                text == null
                        ? ""
                        : text.replaceAll("\\s+", " ");

        float adjustedSize = fontSize;

        float textWidth =
                font.getStringWidth(value)
                        / 1000f * adjustedSize;

        if (textWidth > maxWidth) {

            adjustedSize =
                    adjustedSize *
                            maxWidth / textWidth;
        }


        drawText(
                content,
                font,
                adjustedSize,
                value,
                x,
                y,
                color
        );
    }


    // Centriranje teksta
    private void drawCenteredText(
            PDPageContentStream content,
            PDFont font,
            float fontSize,
            String text,
            float panelX,
            float panelWidth,
            float y,
            Color color

    ) throws IOException {

        float textWidth =
                font.getStringWidth(text)
                        / 1000f * fontSize;


        if (textWidth > panelWidth - 20) {

            fontSize *=
                    (panelWidth - 20) / textWidth;

            textWidth =
                    font.getStringWidth(text)
                            / 1000f * fontSize;
        }


        float x =
                panelX +
                        (panelWidth - textWidth) / 2;


        drawText(
                content,
                font,
                fontSize,
                text,
                x,
                y,
                color
        );
    }


    // Prelamanje teksta na više redaka
    private List<String> wrapText(
            PDFont font,
            String text,
            float fontSize,
            float maxWidth

    ) throws IOException {

        List<String> lines = new ArrayList<>();

        String currentLine = "";


        for (String word : text.split("\\s+")) {

            String candidate =
                    currentLine.isEmpty()

                            ? word

                            : currentLine + " " + word;


            float width =
                    font.getStringWidth(candidate)
                            / 1000f * fontSize;


            if (width > maxWidth &&
                    !currentLine.isEmpty()) {

                lines.add(currentLine);

                currentLine = word;

            } else {

                currentLine = candidate;
            }
        }


        if (!currentLine.isEmpty()) {

            lines.add(currentLine);
        }

        return lines;
    }
}