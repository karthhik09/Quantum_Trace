package com.quantumtrace.organisation.repository;

import com.quantumtrace.organisation.entity.Organisation;
import com.quantumtrace.organisation.entity.OrganisationStatus;
import com.quantumtrace.organisation.entity.OrganisationType;
import com.quantumtrace.organisation.entity.PqcKey;
import com.quantumtrace.organisation.entity.PqcKeyStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:qt_org_repo_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "quantumtrace.minio.auto-create-bucket=false"
})
@Transactional
class OrganisationRepositoryTest {

    @Autowired
    private OrganisationRepository organisationRepository;

    @Autowired
    private PqcKeyRepository pqcKeyRepository;

    @Test
    void savesAndFindsOrganisationWithPqcKey() {
        Organisation org = new Organisation();
        org.setOrganisationId("ORG-MFG-01");
        org.setOrganisationName("Acme Pharma Manufacturing");
        org.setOrganisationType(OrganisationType.MANUFACTURER);
        org.setFabricMspId("Org1MSP");
        org.setStatus(OrganisationStatus.ACTIVE);
        organisationRepository.saveAndFlush(org);

        PqcKey key = new PqcKey();
        key.setKeyId("ORG-MFG-01-KEY-01");
        key.setOrganisationId("ORG-MFG-01");
        key.setAlgorithm("ML-DSA-65");
        key.setPublicKeyReference("pqc://keys/ORG-MFG-01-KEY-01");
        key.setPublicKeyHash("sha256:dummyhashforunitest");
        key.setKeyVersion(1);
        key.setStatus(PqcKeyStatus.ACTIVE);
        pqcKeyRepository.saveAndFlush(key);

        Optional<Organisation> foundOrg = organisationRepository.findByOrganisationId("ORG-MFG-01");
        assertThat(foundOrg).isPresent();
        assertThat(foundOrg.get().getOrganisationType()).isEqualTo(OrganisationType.MANUFACTURER);
        assertThat(foundOrg.get().getCreatedAt()).isNotNull();

        Optional<PqcKey> activeKey = pqcKeyRepository
                .findFirstByOrganisationIdAndStatusOrderByKeyVersionDesc("ORG-MFG-01", PqcKeyStatus.ACTIVE);
        assertThat(activeKey).isPresent();
        assertThat(activeKey.get().getAlgorithm()).isEqualTo("ML-DSA-65");
    }
}
