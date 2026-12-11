package com.webapp.bidtrax.bid;

import com.webapp.bidtrax.auction.Auction;
import com.webapp.bidtrax.auction.AuctionRepository;
import com.webapp.bidtrax.user.User;
import com.webapp.bidtrax.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class BidConcurrencyIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @Autowired
    private BidService bidService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private BidRepository bidRepository;

    @Test
    void concurrentBids_maintainConsistentHighestPrice() throws InterruptedException {
        User seller = userRepository.save(new User("seller@test.com", "Seller", "pass"));
        User bidder = userRepository.save(new User("bidder@test.com", "Bidder", "pass"));

        Auction auction = auctionRepository.save(new Auction(
                "Vintage Watch",
                "Rare collector item",
                new BigDecimal("100.00"),
                Instant.now().plus(1, ChronoUnit.HOURS),
                seller
        ));

        int threadCount = 50;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<BigDecimal>> futures = new ArrayList<>();

        for (int i = 1; i <= threadCount; i++) {
            final BigDecimal bidAmount = BigDecimal.valueOf(100 + i).setScale(2);
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                startLatch.await(); // Сите 50 нишки тргнуваат во иста милисекунда
                try {
                    Bid saved = bidService.placeBid(auction.getId(), bidder.getId(), bidAmount);
                    return saved.getAmount();
                } catch (Exception e) {
                    return null; // Очекувано: дел ќе паднат поради пониска цена или >3 судири
                }
            }));
        }

        readyLatch.await();
        startLatch.countDown();
        executor.shutdown();
        assertThat(executor.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

        BigDecimal maxSuccessfulBid = BigDecimal.ZERO;
        int successfulCount = 0;
        for (Future<BigDecimal> future : futures) {
            try {
                BigDecimal amount = future.get();
                if (amount != null) {
                    successfulCount++;
                    if (amount.compareTo(maxSuccessfulBid) > 0) {
                        maxSuccessfulBid = amount;
                    }
                }
            } catch (ExecutionException ignored) {
            }
        }

        Auction updatedAuction = auctionRepository.findById(auction.getId()).orElseThrow();
        List<Bid> savedBids = bidRepository.findByAuctionIdOrderByAmountDesc(auction.getId());

        assertThat(successfulCount).isGreaterThan(0);
        assertThat(savedBids).hasSize(successfulCount);
        assertThat(updatedAuction.getCurrentPrice()).isEqualByComparingTo(maxSuccessfulBid);
        assertThat(savedBids.get(0).getAmount()).isEqualByComparingTo(maxSuccessfulBid);
    }
}