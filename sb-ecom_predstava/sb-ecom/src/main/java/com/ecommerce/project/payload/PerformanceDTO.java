package com.ecommerce.project.payload;

import com.ecommerce.project.model.PerformanceStatus;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.validator.constraints.URL;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PerformanceDTO {

    private Long performanceId;

    @URL(message = "Slika mora biti ispravna URL adresa.")
    @Size(max = 255, message = "URL slike ne smije biti duži od 255 znakova.")
    private String image;

    @Min(value = 0, message = "Količina ne može biti manja od 0.")
    private Integer totalSeats;

    private Integer availableSeats;

    private Integer quantityInCart;

    private Integer totalInCarts;

    @PositiveOrZero(message = "Vrijednost nije ispravna.")
    private double price;

    private Long hallId;

    private String hallName;

    private String showDescription;

    @PositiveOrZero(message = "Vrijednost nije ispravna.")
    @Max(value = 100, message = "Vrijednsot nije ispravna.")
    private double discount;

    @PositiveOrZero(message = "Posebna cijena mora biti 0 ili više.")
    private double specialPrice;

    //@FutureOrPresent(message = "Datum mora biti sadašnji ili budući.")
    private LocalDateTime localDateTime;

    private Long showId;

    private String categoryName;

    private String showName;

    private PerformanceStatus status;























//    private Long productId;
//    @NotBlank
//    private String productName;
//    private String image;
//    private Integer quantity;
//    @PositiveOrZero
//    private double price;
//    @Size(max = 500)
//    private String description;
//    private double discount;
//    private double specialPrice;
//    private Long showId;
//    private String categoryName;
//    private String showName;
//    private LocalDateTime localDateTime;



}






















