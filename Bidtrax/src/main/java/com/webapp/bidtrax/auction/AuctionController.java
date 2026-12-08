package com.webapp.bidtrax.auction;


import com.webapp.bidtrax.auction.dto.AuctionResponse;
import com.webapp.bidtrax.auction.dto.CreateAuctionRequest;
import com.webapp.bidtrax.common.config.OpenApiConfig;
import com.webapp.bidtrax.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.apache.coyote.Response;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auctions")
@RequiredArgsConstructor
@Tag(name = "Auctions", description = "Create and browse auctions")

public class AuctionController {

    private final AuctionService auctionService;



    @PostMapping
    @Operation(summary = "Create a new auction (requires JWT)")
    @SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME_NAME)
    public ResponseEntity<AuctionResponse> createAuction(
            @Valid @RequestBody CreateAuctionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        AuctionResponse created = auctionService.createAuction(request, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Operation(summary = "List active auctions with pagination")
    @GetMapping
    public ResponseEntity<Page<AuctionResponse>> getActiveAuctions(@PageableDefault(size = 20, sort = "endsAt")Pageable pageable)
    {
        return ResponseEntity.ok(auctionService.getActiveAuctions(pageable));
    }

    @Operation(summary = "Get auction details by ID")
    @GetMapping("/{id}")
    public ResponseEntity<AuctionResponse> getAuctionById(@PathVariable Long id)
    {
        return ResponseEntity.ok(auctionService.getAuctionById(id));
    }
}
