package com.webapp.bidtrax.auction.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;

public record CreateAuctionRequest (
        @NotBlank(message = "Title is required")
        @Size(max=255, message = "Title must not exceed 255 characters")
        String title,

        String description,

        @NotNull(message = "Starting price is required")
        @DecimalMin(value = "0.01", message = "Starting price must be at least 0.01")
        BigDecimal startingPrice,

        @NotNull(message = "End time is required")
        @Future(message = "End time must be in the future")
        Instant endsAt,

        @NotNull(message = "Seller ID is required")
        Long sellerId
){}
