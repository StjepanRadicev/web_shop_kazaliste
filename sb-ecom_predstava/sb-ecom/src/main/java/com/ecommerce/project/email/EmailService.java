package com.ecommerce.project.email;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class EmailService {

    @Value("${app.frontend.url}")
    private String frontendUrl;

    private final RestClient restClient;
    private final String senderEmail;

    public EmailService(
            @Value("${brevo.api.key}") String apiKey,
            @Value("${brevo.sender.email}") String senderEmail) {

        this.senderEmail = senderEmail;

        this.restClient = RestClient.builder()
                .baseUrl("https://api.brevo.com/v3")
                .defaultHeader("api-key", apiKey)
                .build();
    }

    public void sendOrderConfirmation(
            String customerEmail,
            Long orderId,
            Double totalAmount,
            byte[] pdfTickets) {

        String subject =
                "Potvrda kupnje i ulaznice ";

        String content =
                "Poštovani,\n\n" +
                        "Vaša kupnja ulaznica uspješno je završena.\n\n" +

                        "Broj kupnje: " + orderId + "\n" +

                        "Ukupan iznos: " +
                        String.format(
                                Locale.forLanguageTag("hr-HR"),
                                "%.2f",
                                totalAmount
                        ) + " EUR\n\n" +

                       // "Status plaćanja: Plaćeno\n\n" +

                        "Vaše elektroničke ulaznice nalaze se " +
                        "u privitku ove poruke.\n\n" +

                        "Ulaznice možete predočiti u digitalnom " +
                        "ili ispisanom obliku prilikom ulaska u dvoranu.\n\n" +

                        "Svoje ulaznice možete ponovno preuzeti " +
                        "u odjeljku Moje kupnje:\n" +

                        frontendUrl + "/my-orders\n\n" +

                        "Hvala na kupnji i želimo vam ugodan " +
                        "boravak u kazalištu!\n\n" +

                        "Lijep pozdrav,\n" +
                        "Kazalište";


        // Pretvaranje PDF dokumenta u Base64
        String encodedPdf = Base64.getEncoder()
                .encodeToString(pdfTickets);


        Map<String, Object> request = Map.of(

                "sender", Map.of(
                        "name", "Kazalište",
                        "email", senderEmail
                ),

                "to", List.of(
                        Map.of("email", customerEmail)
                ),

                "subject", subject,

                "textContent", content,

                "attachment", List.of(

                        Map.of(
                                "name", "ulaznice-" + orderId + ".pdf",
                                "content", encodedPdf
                        )
                )
        );


        restClient.post()
                .uri("/smtp/email")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity();
    }




    public void sendVerificationEmail(
            String customerEmail,
            String verificationToken) {

        String verificationUrl =
                frontendUrl + "/verify-email?token=" + verificationToken;

        String subject = "Potvrdite svoju e-mail adresu";

        String content =
                "Poštovani,\n\n" +
                        "Hvala na registraciji!\n\n" +
                        "Za potvrdu svoje e-mail adrese kliknite na sljedeći link:\n\n" +
                        verificationUrl + "\n\n" +
                        "Link vrijedi 24 sata.\n\n" +
                        "Ako niste zatražili registraciju, zanemarite ovu poruku.\n\n" +
                        "Lijep pozdrav,\n" +
                        "Kazalište";

        Map<String, Object> request = Map.of(
                "sender", Map.of(
                        "name", "Kazalište",
                        "email", senderEmail
                ),
                "to", List.of(
                        Map.of("email", customerEmail)
                ),
                "subject", subject,
                "textContent", content
        );

        restClient.post()
                .uri("/smtp/email")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity();
    }

}