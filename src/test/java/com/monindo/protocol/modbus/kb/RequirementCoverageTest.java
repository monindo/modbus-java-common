package com.monindo.protocol.modbus.kb;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The requirement identifiers of the tests exist, and the committed matrix agrees with the sources. */
class RequirementCoverageTest {

    @Test
    void everyKnowledgeBaseIdentifierExistsAndTierZeroIsCovered() throws IOException {
        Object document = Json.parse(Files.readString(Kb.requireKb().resolve("requirements/requirements.json")));
        List<String> tierZero = Json.array(Json.object(document).get("requirements")).stream().map(Json::object)
                .filter(r -> Long.valueOf(0).equals(r.get("tier"))).map(r -> (String) r.get("id")).toList();
        RequirementChecks.knowledgeBaseIdentifiersExist(tierZero);
    }

    @Test
    void securityIdentifiersExistAndVerifiedOnesHaveATest() throws IOException {
        RequirementChecks.securityIdentifiersAgree();
    }

    @Test
    void matrixIsUpToDate() throws IOException {
        RequirementChecks.matrixIsUpToDate("modbus-common");
    }
}
