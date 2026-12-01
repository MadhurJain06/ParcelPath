package com.parcelpath.parcel.service;

import com.parcelpath.parcel.dto.HistoryResponse;
import com.parcelpath.parcel.dto.MarkReadyRequest;
import com.parcelpath.parcel.dto.PageResponse;
import com.parcelpath.parcel.dto.ParcelDetailsResponse;
import com.parcelpath.parcel.dto.ParcelListItem;
import com.parcelpath.parcel.dto.ParcelRegistrationRequest;
import com.parcelpath.parcel.dto.ParcelResponse;
import com.parcelpath.parcel.dto.ReadyResponse;
import com.parcelpath.parcel.entity.HistorySource;
import com.parcelpath.parcel.entity.Parcel;
import com.parcelpath.parcel.entity.ParcelRole;
import com.parcelpath.parcel.entity.ParcelStatus;
import com.parcelpath.parcel.entity.ParcelStatusHistory;
import com.parcelpath.parcel.entity.ParcelCollection;
import com.parcelpath.parcel.dto.PickupOtpResponse;
import com.parcelpath.parcel.dto.PickupVerificationRequest;
import com.parcelpath.parcel.dto.PickupVerificationResponse;
import com.parcelpath.parcel.exception.InvalidParcelStateException;
import com.parcelpath.parcel.exception.InvalidRequestException;
import com.parcelpath.parcel.exception.ParcelNotFoundException;
import com.parcelpath.parcel.repository.ParcelRepository;
import com.parcelpath.parcel.repository.ParcelStatusHistoryRepository;
import com.parcelpath.parcel.security.AuthenticatedActor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.Year;
import java.time.ZoneOffset;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ParcelService {

    private final ParcelRepository parcelRepository;
    private final ParcelStatusHistoryRepository historyRepository;
    private final RequestIdempotencyService idempotencyService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final com.parcelpath.parcel.repository.ParcelCollectionRepository collectionRepository;
    private final RestClient pickupClient;
    private final String internalServiceToken;

    public ParcelService(ParcelRepository parcelRepository,
                         ParcelStatusHistoryRepository historyRepository,
                         RequestIdempotencyService idempotencyService,
                         JdbcTemplate jdbcTemplate,
                         ObjectMapper objectMapper,
                         com.parcelpath.parcel.repository.ParcelCollectionRepository collectionRepository,
                         RestClient pickupRestClient,
                         @Value("${parcelpath.internal.service-token}") String internalServiceToken) {
        this.parcelRepository = parcelRepository;
        this.historyRepository = historyRepository;
        this.idempotencyService = idempotencyService;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.collectionRepository=collectionRepository; this.pickupClient=pickupRestClient; this.internalServiceToken=internalServiceToken;
    }

    @Transactional
    public RequestIdempotencyService.StoredResponse<ParcelResponse> register(
            ParcelRegistrationRequest request, String key, AuthenticatedActor actor) {
        ParcelRegistrationRequest canonical = new ParcelRegistrationRequest(request.studentId(),
                clean(request.carrier()), clean(request.carrierReference()), clean(request.description()));
        return idempotencyService.execute("parcel.registration.v1", actor.id(), key, canonical,
                ParcelResponse.class, 201, () -> createParcel(canonical, actor));
    }

    @Transactional(readOnly = true)
    public ParcelDetailsResponse get(UUID parcelId, AuthenticatedActor actor) {
        Parcel parcel = findParcel(parcelId);
        ensureOwnerOrStaff(parcel, actor);
        return ParcelDetailsResponse.from(parcel);
    }

    @Transactional(readOnly = true)
    public PageResponse<ParcelListItem> myParcels(AuthenticatedActor actor, int page, int size) {
        return PageResponse.from(parcelRepository.findAll(specification(actor.id(), null, null), pageRequest(page, size)),
                ParcelListItem::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<ParcelListItem> list(AuthenticatedActor actor, UUID studentId, ParcelStatus status,
                                             String trackingCode, int page, int size) {
        if (actor.role() == ParcelRole.STUDENT && studentId != null) {
            throw new InvalidRequestException("Student parcel queries cannot specify studentId.");
        }
        UUID ownerFilter = actor.role() == ParcelRole.STUDENT ? actor.id() : studentId;
        return PageResponse.from(parcelRepository.findAll(
                specification(ownerFilter, status, clean(trackingCode)), pageRequest(page, size)),
                ParcelListItem::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<HistoryResponse> history(UUID parcelId, AuthenticatedActor actor, int page, int size) {
        Parcel parcel = findParcel(parcelId);
        ensureOwnerOrStaff(parcel, actor);
        validatePage(page, size);
        Page<HistoryResponse> history = historyRepository.findByParcel_Id(parcelId,
                        PageRequest.of(page, size, Sort.by(Sort.Order.asc("changedAt"), Sort.Order.asc("id"))))
                .map(HistoryResponse::from);
        return PageResponse.from(history, item -> item);
    }

    @Transactional
    public RequestIdempotencyService.StoredResponse<ReadyResponse> markReady(
            UUID parcelId, MarkReadyRequest request, String key, AuthenticatedActor actor) {
        MarkReadyRequest canonical = request == null ? new MarkReadyRequest(null)
                : new MarkReadyRequest(clean(request.reason()));
        if (key == null) {
            return new RequestIdempotencyService.StoredResponse<>(200, doMarkReady(parcelId, canonical, actor));
        }
        return idempotencyService.execute("parcel.ready.v1", actor.id(), key,
                new ReadyFingerprint(parcelId, canonical.reason()), ReadyResponse.class, 200,
                () -> doMarkReady(parcelId, canonical, actor));
    }

    @Transactional
    public PickupOtpResponse requestPickupOtp(UUID parcelId,String key,AuthenticatedActor actor){
        if(actor.role()!=ParcelRole.STUDENT) throw new org.springframework.security.access.AccessDeniedException("Only the parcel owner can request a pickup code.");
        Parcel parcel=findParcel(parcelId);
        if(!parcel.getStudentId().equals(actor.id())) throw new ParcelNotFoundException();
        if(parcel.getStatus()!=ParcelStatus.AWAITING_PICKUP) throw new InvalidParcelStateException("Parcel is not awaiting pickup.");
        try {
            return pickupClient.post().uri("/internal/v1/otp/issue")
                    .header("X-ParcelPath-Service-Token",internalServiceToken).header("Idempotency-Key",key)
                    .body(new PickupIssueRequest(parcelId,actor.id())).retrieve().body(PickupOtpResponse.class);
        } catch (org.springframework.web.client.RestClientResponseException exception) {
            if(exception.getStatusCode().value()==429) throw new com.parcelpath.parcel.exception.PickupCooldownException();
            if(exception.getStatusCode().value()==409) throw new com.parcelpath.parcel.exception.IdempotencyConflictException();
            throw new com.parcelpath.parcel.exception.PickupServiceUnavailableException();
        } catch (org.springframework.web.client.ResourceAccessException exception) {
            throw new com.parcelpath.parcel.exception.PickupServiceUnavailableException();
        } catch (org.springframework.web.client.RestClientException exception) {
            throw new com.parcelpath.parcel.exception.PickupServiceUnavailableException();
        }
    }

    @Transactional
    public PickupVerificationResponse verifyPickup(UUID parcelId,PickupVerificationRequest request,String key,AuthenticatedActor actor){
        if(actor.role()!=ParcelRole.ADMIN && actor.role()!=ParcelRole.RECEPTIONIST) throw new org.springframework.security.access.AccessDeniedException("Staff role is required to verify pickup.");
        return idempotencyService.execute("parcel.pickup.verify.v1",actor.id(),key,
                new PickupVerificationFingerprint(parcelId,request.otp()),PickupVerificationResponse.class,200,
                () -> doVerifyPickup(parcelId,request.otp(),key,actor)).body();
    }

    private PickupVerificationResponse doVerifyPickup(UUID parcelId,String code,String key,AuthenticatedActor actor){
        Parcel parcel=findParcel(parcelId);
        if(parcel.getStatus()!=ParcelStatus.AWAITING_PICKUP) throw new InvalidParcelStateException("Parcel is not awaiting pickup.");
        PickupInternalVerification verified;
        try {
            verified=pickupClient.post().uri("/internal/v1/otp/verify")
                    .header("X-ParcelPath-Service-Token",internalServiceToken)
                    .body(new PickupVerifyRequest(parcelId,actor.id(),code,key)).retrieve().body(PickupInternalVerification.class);
        } catch (org.springframework.web.client.RestClientResponseException exception) {
            if(exception.getStatusCode().value()==409) throw new com.parcelpath.parcel.exception.IdempotencyConflictException();
            throw new com.parcelpath.parcel.exception.PickupServiceUnavailableException();
        } catch (org.springframework.web.client.RestClientException exception) {
            throw new com.parcelpath.parcel.exception.PickupServiceUnavailableException();
        }
        if(verified==null || !verified.verified()) {
            String resultCode=verified==null?"OTP_INVALID":verified.resultCode();
            if("OTP_LOCKED".equals(resultCode)) throw new com.parcelpath.parcel.exception.PickupAttemptsLockedException();
            throw new com.parcelpath.parcel.exception.PickupVerificationException(resultCode);
        }
        Instant now=Instant.now(); parcel.markCollected(now); parcelRepository.saveAndFlush(parcel);
        historyRepository.save(new ParcelStatusHistory(UUID.randomUUID(),parcel,ParcelStatus.AWAITING_PICKUP,
                ParcelStatus.COLLECTED,actor.id(),now,HistorySource.PICKUP,null));
        collectionRepository.saveAndFlush(new ParcelCollection(UUID.randomUUID(),parcel,parcel.getStudentId(),actor.id(),now,verified.operationId()));
        return new PickupVerificationResponse(parcelId,ParcelStatus.COLLECTED,now,actor.id(),parcel.getVersion());
    }

    private record PickupIssueRequest(UUID parcelId,UUID studentId){}
    private record PickupVerifyRequest(UUID parcelId,UUID requestedBy,String otp,String idempotencyKey){}
    private record PickupInternalVerification(boolean verified,String resultCode,UUID operationId){}
    private record PickupVerificationFingerprint(UUID parcelId,String otp){}

    private ParcelResponse createParcel(ParcelRegistrationRequest request, AuthenticatedActor actor) {
        long number = jdbcTemplate.queryForObject("SELECT nextval('parcel_tracking_number_seq')", Long.class);
        String trackingCode = "PP-%d-%06d".formatted(Year.now(ZoneOffset.UTC).getValue(), number);
        Instant now = Instant.now();
        Parcel parcel = parcelRepository.saveAndFlush(new Parcel(UUID.randomUUID(), trackingCode,
                request.studentId(), request.carrier(), request.carrierReference(), request.description(), actor.id(), now));
        historyRepository.save(new ParcelStatusHistory(UUID.randomUUID(), parcel, null,
                ParcelStatus.RECEIVED, actor.id(), now, HistorySource.INTAKE, null));
        return ParcelResponse.from(parcel);
    }

    private ReadyResponse doMarkReady(UUID parcelId, MarkReadyRequest request, AuthenticatedActor actor) {
        Parcel parcel = findParcel(parcelId);
        ParcelStatus previousStatus = parcel.getStatus();
        Instant now = Instant.now();
        parcel.markReady(now);
        parcelRepository.saveAndFlush(parcel);
        historyRepository.save(new ParcelStatusHistory(UUID.randomUUID(), parcel, previousStatus,
                ParcelStatus.AWAITING_PICKUP, actor.id(), now, HistorySource.READY, request.reason()));
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "parcelId", parcel.getId().toString(),
                    "studentId", parcel.getStudentId().toString(),
                    "trackingCode", parcel.getTrackingCode()));
            jdbcTemplate.update("""
                    INSERT INTO notification_outbox
                        (id, event_type, aggregate_id, payload, created_at, attempt_count)
                    VALUES (?, 'PARCEL_READY', ?, CAST(? AS jsonb), ?, 0)
                    """, UUID.randomUUID(), parcel.getId(), payload, Timestamp.from(now));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Notification event could not be recorded.", exception);
        }
        return ReadyResponse.from(parcel);
    }

    private Parcel findParcel(UUID parcelId) {
        return parcelRepository.findById(parcelId).orElseThrow(ParcelNotFoundException::new);
    }

    private void ensureOwnerOrStaff(Parcel parcel, AuthenticatedActor actor) {
        if (actor.role() == ParcelRole.STUDENT && !parcel.getStudentId().equals(actor.id())) {
            throw new ParcelNotFoundException();
        }
    }

    private Specification<Parcel> specification(UUID studentId, ParcelStatus status, String trackingCode) {
        return (root, query, builder) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (studentId != null) predicates.add(builder.equal(root.get("studentId"), studentId));
            if (status != null) predicates.add(builder.equal(root.get("status"), status));
            if (trackingCode != null) predicates.add(builder.equal(root.get("trackingCode"), trackingCode));
            return builder.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }

    private PageRequest pageRequest(int page, int size) {
        validatePage(page, size);
        return PageRequest.of(page, size, Sort.by(Sort.Order.desc("receivedAt"), Sort.Order.desc("id")));
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidRequestException("page must be non-negative and size must be between 1 and 100.");
        }
    }

    private String clean(String value) {
        if (value == null) return null;
        String stripped = value.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    private record ReadyFingerprint(UUID parcelId, String reason) {
    }
}
