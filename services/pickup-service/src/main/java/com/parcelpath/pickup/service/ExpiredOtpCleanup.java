package com.parcelpath.pickup.service;

import com.parcelpath.pickup.repository.PickupOtpRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ExpiredOtpCleanup {
    private final PickupOtpRepository repository;
    public ExpiredOtpCleanup(PickupOtpRepository repository){this.repository=repository;}
    @Scheduled(fixedDelay=60_000)
    @Transactional
    public void clearExpiredResponseCopies(){repository.expireAndClearResponses();}
}
