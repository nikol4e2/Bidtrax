package com.webapp.bidtrax.bid;

import com.webapp.bidtrax.auction.Auction;
import com.webapp.bidtrax.auction.AuctionRepository;
import com.webapp.bidtrax.user.User;
import com.webapp.bidtrax.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BidServiceTest {

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private BidRepository bidRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    private Clock fixedClock;
    private BidAttemptService bidAttemptService;
    private BidService bidService;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-12-05T12:00:00Z"), ZoneOffset.UTC);
        bidAttemptService = new BidAttemptService(auctionRepository, bidRepository, userRepository,applicationEventPublisher);
        bidService = new BidService(bidAttemptService, fixedClock, bidRepository);
    }

    private User createUserWithId(Long id, String email) {
        User user = new User(email, "User " + id, "password");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    @Test
    void placeBid_validBid_updatesPriceAndSavesBid() {
        User seller = createUserWithId(1L, "seller@bidtrax.com");
        User bidder = createUserWithId(2L, "bidder@bidtrax.com");

        Auction auction = new Auction(
                "MacBook Pro",
                "M3 Max",
                new BigDecimal("1000.00"),
                Instant.now(fixedClock).plus(1, ChronoUnit.HOURS),
                seller
        );

        when(auctionRepository.findById(10L)).thenReturn(Optional.of(auction));
        when(userRepository.findById(2L)).thenReturn(Optional.of(bidder));
        when(bidRepository.save(any(Bid.class))).thenAnswer(inv -> inv.getArgument(0));

        Bid result = bidService.placeBid(10L, 2L, new BigDecimal("1050.00"));

        assertThat(result.getAmount()).isEqualByComparingTo("1050.00");
        assertThat(auction.getCurrentPrice()).isEqualByComparingTo("1050.00");
        verify(bidRepository).save(any(Bid.class));
    }

    @Test
    void placeBid_lowerOrEqualThanCurrentPrice_throwsException() {
        User seller = createUserWithId(1L, "seller@bidtrax.com");
        Auction auction = new Auction(
                "MacBook Pro",
                "M3 Max",
                new BigDecimal("1000.00"),
                Instant.now(fixedClock).plus(1, ChronoUnit.HOURS),
                seller
        );

        when(auctionRepository.findById(10L)).thenReturn(Optional.of(auction));

        assertThatThrownBy(() -> bidService.placeBid(10L, 2L, new BigDecimal("1000.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("greater than current price");

        verify(bidRepository, never()).save(any());
    }

    @Test
    void placeBid_sellerBidsOnOwnAuction_throwsException() {
        User seller = createUserWithId(1L, "seller@bidtrax.com");
        Auction auction = new Auction(
                "MacBook Pro",
                "M3 Max",
                new BigDecimal("1000.00"),
                Instant.now(fixedClock).plus(1, ChronoUnit.HOURS),
                seller
        );

        when(auctionRepository.findById(10L)).thenReturn(Optional.of(auction));

        assertThatThrownBy(() -> bidService.placeBid(10L, 1L, new BigDecimal("1100.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Seller cannot bid on own auction");
    }
    @Test
    void placeBid_expiredAuction_throwsException() {
        User seller = createUserWithId(1L, "seller@bidtrax.com");
        Auction auction = new Auction(
                "MacBook Pro",
                "M3 Max",
                new BigDecimal("1000.00"),
                Instant.now(fixedClock).minus(1, ChronoUnit.MINUTES),
                seller
        );

        when(auctionRepository.findById(10L)).thenReturn(Optional.of(auction));

        assertThatThrownBy(() -> bidService.placeBid(10L, 2L, new BigDecimal("1100.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Auction is not active or has ended");
    }

}