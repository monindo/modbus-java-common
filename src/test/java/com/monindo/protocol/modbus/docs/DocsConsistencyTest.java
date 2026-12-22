package com.monindo.protocol.modbus.docs;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Documentation consistency of modbus-common (see DocChecks in the modbus-common test-jar). */
class DocsConsistencyTest {

    static final List<String> MANDATORY = List.of(
            "README.md", "AGENTS.md", "NOTICE", "LICENSE", "SECURITY.md",
            "docs/README.md", "docs/modbus/codec-reference.md", "docs/modbus/dependency-licenses.md",
            "internal/README.md", "internal/modbus/knowledge-base-consumption.md",
            "internal/modbus/requirement-coverage.md", "internal/modbus/feature-matrix.md",
            "internal/modbus/provenance.md", "internal/modbus/building.md",
            "internal/security/SECURE_DEVELOPMENT_LIFECYCLE.md", "internal/security/SECURITY_REQUIREMENTS.md",
            "internal/security/THREAT_MODEL.md", "internal/security/TRUST_BOUNDARIES.md",
            "internal/security/ATTACK_SURFACE.md", "internal/security/SECURITY_DESIGN_DECISIONS.md",
            "internal/security/SECURE_CODING_GUIDELINES.md", "internal/security/INPUT_VALIDATION.md",
            "internal/security/ERROR_HANDLING.md", "internal/security/FUZZING_STRATEGY.md",
            "internal/security/STATIC_ANALYSIS.md", "internal/security/SECURITY_TEST_STRATEGY.md",
            "internal/security/SECURITY_TEST_RESULTS.md", "internal/security/SECURITY_VERIFICATION_MATRIX.md",
            "docs/modbus/serial-channel-reference.md",
            "docs/modbus/tls-reference.md",
            "docs/modbus/diagnostics-reference.md",
            "docs/modbus/create-test-certificates.md",
            "docs/modbus/point-map-reference.md",
            "internal/modbus/benchmarks.md",
            "internal/security/SECURITY_POLICY.md",
            "internal/security/SECURITY_ASSUMPTIONS.md",
            "internal/security/SECURITY_SCOPE.md",
            "internal/security/SECURITY_ARCHITECTURE.md",
            "internal/security/RESOURCE_MANAGEMENT.md",
            "internal/security/DEPENDENCY_SECURITY.md",
            "internal/compliance/IEC_62443_APPLICABILITY.md",
            "internal/compliance/IEC_62443_REQUIREMENTS_MAPPING.md",
            "internal/compliance/SECURITY_LEVEL_ASSESSMENT.md",
            "internal/compliance/SECURITY_ASSURANCE_CASE.md",
            "internal/compliance/RESIDUAL_RISKS.md",
            "internal/maintenance/VULNERABILITY_MANAGEMENT.md",
            "internal/maintenance/SECURITY_PATCH_MANAGEMENT.md",
            "internal/maintenance/SECURITY_UPDATE_POLICY.md",
            "internal/maintenance/SECURITY_INCIDENT_HANDLING.md",
            "internal/maintenance/SECURITY_RELEASE_CHECKLIST.md",
            "internal/maintenance/CI_AND_PUBLISHING.md");

    @Test
    void mandatoryDocumentsExistAndAreIndexed() throws IOException {
        DocChecks.mandatoryDocumentsExistAndAreIndexed(MANDATORY);
    }

    @Test
    void linksAndPathsResolve() throws IOException {
        DocChecks.linksAndPathsResolve();
    }

    @Test
    void securityStatusesAreKnown() throws IOException {
        DocChecks.securityStatusesAreKnown(List.of("internal/security/SECURITY_REQUIREMENTS.md",
                "internal/security/SECURITY_VERIFICATION_MATRIX.md"));
    }

    @Test
    void publicDocumentsStayPublic() throws IOException {
        DocChecks.publicDocumentsStayPublic();
    }

    @Test
    void changelogIsCurrent() throws IOException {
        DocChecks.changelogIsCurrent();
    }

    @Test
    void javadocSnippetsAreTested() throws IOException {
        DocChecks.javadocSnippetsAreTested();
    }
}
