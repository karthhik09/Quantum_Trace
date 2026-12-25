package com.quantumtrace.storage.service;

import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.evidence.service.HashingService;
import com.quantumtrace.storage.domain.EvidenceReplica;
import com.quantumtrace.storage.domain.ReplicaStatus;
import com.quantumtrace.storage.repository.EvidenceReplicaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Tracks evidence object replicas, verifies replica integrity, and supports
 * controlled recovery from a verified healthy replica when another replica is
 * missing or corrupted.
 * <p>
 * Note: Distributed multi-node MinIO erasure coding and automated scheduled
 * healing are documented as planned production capabilities.
 */
@Service
public class ReplicaService {

    public static final String PRIMARY_NODE = "primary";
    private static final Logger log = LoggerFactory.getLogger(ReplicaService.class);

    private final EvidenceReplicaRepository replicaRepository;
    private final ObjectStorageService objectStorageService;
    private final HashingService hashingService;
    private final Clock clock;

    @Autowired
    public ReplicaService(
            EvidenceReplicaRepository replicaRepository,
            ObjectStorageService objectStorageService,
            HashingService hashingService
    ) {
        this(replicaRepository, objectStorageService, hashingService, Clock.systemUTC());
    }

    ReplicaService(
            EvidenceReplicaRepository replicaRepository,
            ObjectStorageService objectStorageService,
            HashingService hashingService,
            Clock clock
    ) {
        this.replicaRepository = replicaRepository;
        this.objectStorageService = objectStorageService;
        this.hashingService = hashingService;
        this.clock = clock;
    }

    @Transactional
    public EvidenceReplica registerReplica(
            String evidenceId,
            String storageNode,
            String bucketName,
            String objectKey,
            String sha256Hash,
            long sizeBytes
    ) {
        Optional<EvidenceReplica> existing = replicaRepository.findByEvidenceIdAndStorageNode(evidenceId, storageNode);
        if (existing.isPresent()) {
            return existing.get();
        }
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        EvidenceReplica replica = new EvidenceReplica(
                UUID.randomUUID().toString(),
                evidenceId,
                storageNode,
                bucketName,
                objectKey,
                sha256Hash,
                sizeBytes,
                ReplicaStatus.AVAILABLE,
                now,
                now
        );
        return replicaRepository.save(replica);
    }

    @Transactional
    public EvidenceReplica verifyReplica(String evidenceId, String storageNode) {
        EvidenceReplica replica = replicaRepository.findByEvidenceIdAndStorageNode(evidenceId, storageNode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Replica not found for evidenceId='" + evidenceId + "', node='" + storageNode + "'"
                ));

        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        if (!objectStorageService.exists(replica.getBucketName(), replica.getObjectKey())) {
            replica.updateVerification(ReplicaStatus.MISSING, now);
            log.warn("Replica missing for evidence '{}' on node '{}'", evidenceId, storageNode);
            return replicaRepository.save(replica);
        }

        byte[] content = objectStorageService.download(replica.getBucketName(), replica.getObjectKey());
        String actualHash = hashingService.sha256Hex(content);
        if (actualHash.equals(replica.getSha256Hash())) {
            replica.updateVerification(ReplicaStatus.AVAILABLE, now);
        } else {
            replica.updateVerification(ReplicaStatus.CORRUPTED, now);
            log.error("Replica corrupted for evidence '{}' on node '{}': expected={}, actual={}",
                    evidenceId, storageNode, replica.getSha256Hash(), actualHash);
        }
        return replicaRepository.save(replica);
    }

    @Transactional
    public boolean recoverReplica(String evidenceId, String targetNode) {
        EvidenceReplica target = replicaRepository.findByEvidenceIdAndStorageNode(evidenceId, targetNode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Target replica not found for evidenceId='" + evidenceId + "', node='" + targetNode + "'"
                ));

        List<EvidenceReplica> candidates = replicaRepository.findByEvidenceIdOrderByStorageNodeAsc(evidenceId).stream()
                .filter(r -> !r.getStorageNode().equals(targetNode))
                .filter(r -> r.getStatus() == ReplicaStatus.AVAILABLE)
                .toList();

        for (EvidenceReplica source : candidates) {
            if (!objectStorageService.exists(source.getBucketName(), source.getObjectKey())) {
                continue;
            }
            byte[] sourceBytes = objectStorageService.download(source.getBucketName(), source.getObjectKey());
            String sourceHash = hashingService.sha256Hex(sourceBytes);
            if (!sourceHash.equals(target.getSha256Hash())) {
                continue;
            }
            objectStorageService.upload(
                    target.getBucketName(), target.getObjectKey(), sourceBytes, "application/json; charset=utf-8"
            );
            target.updateVerification(ReplicaStatus.AVAILABLE, Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
            replicaRepository.save(target);
            log.info("Recovered evidence '{}' replica '{}' from healthy node '{}'",
                    evidenceId, targetNode, source.getStorageNode());
            return true;
        }

        log.warn("No healthy replica available to recover evidence '{}' on node '{}'", evidenceId, targetNode);
        return false;
    }
}
