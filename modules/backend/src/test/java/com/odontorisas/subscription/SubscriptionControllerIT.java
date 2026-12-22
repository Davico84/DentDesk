package com.odontorisas.subscription;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** La API de suscripciones (add-subscriptions D7): quién entra, qué campos salen y qué se valida. */
@SpringBootTest
class SubscriptionControllerIT extends AbstractSubscriptionHttpIT {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("America/Lima"));

    @AfterEach
    void withoutPrice() throws Exception {
        asOwner("UPDATE subscription_plan SET list_price = NULL");
    }

    private static String payment(String amount, String months, String transferredOn, String operation) {
        return "{\"planCode\":\"BASIC\",\"amount\":" + amount + ",\"months\":" + months + ",\"transferredOn\":\""
            + transferredOn + "\",\"operationNumber\":\"" + operation + "\",\"requestId\":\"" + UUID.randomUUID() + "\"}";
    }

    private static String validPayment() {
        return payment("120.00", "1", TODAY.toString(), "00451287");
    }

    private static String courtesy(String days, String reason) {
        return "{\"days\":" + days + ",\"reason\":\"" + reason + "\",\"requestId\":\"" + UUID.randomUUID() + "\"}";
    }

    private static String subscription(Clinic clinic) {
        return "/platform/organizations/" + clinic.orgId() + "/subscription";
    }

    private static Map<String, Object> json(ResultActions result) throws Exception {
        return JsonPath.read(result.andExpect(status().is2xxSuccessful()).andReturn().getResponse()
            .getContentAsString(StandardCharsets.UTF_8), "$");
    }

    // ---- quién ----

    @Test
    void only_the_platform_reaches_the_platform_operations() throws Exception {
        Clinic clinic = clinic(10);
        Map<String, HttpMethod> operations = Map.of(
            "/platform/organizations", GET,
            subscription(clinic), GET,
            subscription(clinic) + "/payments", POST,
            subscription(clinic) + "/courtesies", POST,
            subscription(clinic) + "/periods/1/annulment", POST,
            "/platform/plans", GET,
            "/platform/plans/BASIC/list-price", PUT);
        for (var operation : operations.entrySet()) {
            String body = operation.getValue() == GET ? null
                : operation.getKey().endsWith("payments") ? validPayment()
                : operation.getKey().endsWith("courtesies") ? courtesy("5", "x")
                : operation.getKey().endsWith("annulment") ? "{\"reason\":\"x\"}" : "{\"listPrice\":10}";
            call(operation.getValue(), operation.getKey(), null, body).andExpect(status().isUnauthorized());
            for (String token : new String[] {clinic.admin(), clinic.member()}) {
                call(operation.getValue(), operation.getKey(), token, body).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.type").value(endsWith("/errors/access-denied")));
            }
        }
        assertThat(countAsOwner("SELECT count(*) FROM subscription_period WHERE organization_id = " + clinic.orgId())).isZero();
    }

    /** Ni fechas ni montos para quien no es ADMIN. */
    @Test
    void a_member_only_learns_whether_the_clinic_is_read_only_and_its_modules() throws Exception {
        Clinic clinic = clinic(-8);
        for (String token : new String[] {clinic.admin(), clinic.member()}) {
            Map<String, Object> body = json(call(GET, "/organizations/me/subscription", token, null));
            assertThat(body).containsOnlyKeys("readOnly", "modules").containsEntry("readOnly", true);
        }
        call(GET, "/organizations/me/subscription/detail", clinic.member(), null).andExpect(status().isForbidden());
        call(GET, "/organizations/me/subscription/detail", null, null).andExpect(status().isUnauthorized());
        call(GET, "/organizations/me/subscription", null, null).andExpect(status().isUnauthorized());
    }

    // ---- la clínica ----

    @Test
    void the_admin_sees_the_status_the_periods_and_the_price_of_its_own_clinic() throws Exception {
        Clinic clinic = clinic(7);
        Clinic other = clinic(7);
        String platform = platformToken();
        call(POST, subscription(other) + "/payments", platform, validPayment()).andExpect(status().isCreated());

        Map<String, Object> trial = json(call(GET, "/organizations/me/subscription/detail", clinic.admin(), null));
        assertThat(trial).containsOnlyKeys("status", "periods", "plans");
        @SuppressWarnings("unchecked")
        Map<String, Object> status = (Map<String, Object>) trial.get("status");
        assertThat(status).containsEntry("state", "TRIAL").containsEntry("daysLeft", 7).containsEntry("expiresSoon", true)
            .containsEntry("coveredUntil", TODAY.plusDays(7).toString())
            .containsEntry("readOnlyFrom", TODAY.plusDays(15).toString());
        assertThat((List<?>) trial.get("periods")).as("el pago de otra clínica no aparece").isEmpty();

        call(GET, "/organizations/me/subscription/detail", clinic.admin(), null)
            .andExpect(jsonPath("$.plans[?(@.code == 'BASIC')].listPrice").value(contains((Object) null)));
        call(PUT, "/platform/plans/BASIC/list-price", platform, "{\"listPrice\":150.00}").andExpect(status().isOk());
        call(GET, "/organizations/me/subscription/detail", clinic.admin(), null)
            .andExpect(jsonPath("$.plans[?(@.code == 'BASIC')].listPrice").value(contains(150.00)));

        call(POST, subscription(clinic) + "/payments", platform, validPayment()).andExpect(status().isCreated());
        call(GET, "/organizations/me/subscription/detail", clinic.admin(), null)
            .andExpect(jsonPath("$.status.expiresSoon").value(false))
            .andExpect(jsonPath("$.periods.length()").value(1))
            .andExpect(jsonPath("$.periods[0].amount").value(120.00))
            .andExpect(jsonPath("$.periods[0].annulled").value(false))
            .andExpect(jsonPath("$.periods[0].registeredByName").doesNotExist());
    }

    @Test
    void the_warning_starts_seven_days_before_not_eight() throws Exception {
        for (Map.Entry<Integer, Boolean> e : Map.of(8, false, 7, true, 0, true, -1, false).entrySet()) {
            call(GET, "/organizations/me/subscription/detail", clinic(e.getKey()).admin(), null)
                .andExpect(jsonPath("$.status.expiresSoon").value(e.getValue()));
        }
    }

    // ---- la plataforma ----

    @Test
    void the_platform_lists_by_expiry_without_patient_or_staff_data() throws Exception {
        Clinic active = clinic(20);
        Clinic readOnly = clinic(-30);
        Clinic grace = clinic(-2);

        String body = call(GET, "/platform/organizations", platformToken(), null).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<Map<String, Object>> rows = JsonPath.read(body, "$");
        List<Long> mine = rows.stream().map(r -> ((Number) r.get("organizationId")).longValue())
            .filter(List.of(active.orgId(), readOnly.orgId(), grace.orgId())::contains).toList();
        assertThat(mine).containsExactly(readOnly.orgId(), grace.orgId(), active.orgId());
        assertThat(rows.getFirst()).containsOnlyKeys("organizationId", "name", "slug", "status");
        List<String> states = JsonPath.read(body, "$[?(@.organizationId == " + grace.orgId() + ")].status.state");
        assertThat(states).containsExactly("GRACE");
    }

    @Test
    void the_platform_registers_retries_annuls_and_reads_the_history() throws Exception {
        Clinic clinic = clinic(5);
        String platform = platformToken();
        String payment = validPayment();

        Map<String, Object> created = json(call(POST, subscription(clinic) + "/payments", platform, payment)
            .andExpect(status().isCreated()));
        call(POST, subscription(clinic) + "/payments", platform, payment).andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(created.get("id")));
        call(POST, subscription(clinic) + "/payments", platform, payment.replace("120.00", "130.00"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value(endsWith("/errors/subscription-request-reused")));
        call(POST, subscription(clinic) + "/courtesies", platform, courtesy("5", "Caída del servicio"))
            .andExpect(status().isCreated());

        String annulment = subscription(clinic) + "/periods/" + created.get("id") + "/annulment";
        call(POST, annulment, platform, "{\"reason\":\"Monto mal\"}").andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value(endsWith("/errors/subscription-period-not-last")));
        call(POST, annulment, platform, "{\"reason\":\"  \"}").andExpect(status().isBadRequest());

        call(GET, subscription(clinic), platform, null).andExpect(status().isOk())
            .andExpect(jsonPath("$.periods.length()").value(2))
            .andExpect(jsonPath("$.periods[0].kind").value("COURTESY"))
            .andExpect(jsonPath("$.periods[0].planCode").value("BASIC"))
            .andExpect(jsonPath("$.periods[1].registeredByName").value("Plataforma"));
        call(GET, "/platform/organizations/999999999/subscription", platform, null).andExpect(status().isNotFound());
    }

    @Test
    void invalid_data_is_rejected_naming_the_field_and_nothing_is_saved() throws Exception {
        Clinic clinic = clinic(5);
        String platform = platformToken();
        String today = TODAY.toString();
        Map<String, String> payments = Map.of(
            payment("0", "1", today, "1"), "amount",
            payment("10.555", "1", today, "1"), "amount",
            payment("10", "0", today, "1"), "months",
            payment("10", "25", today, "1"), "months",
            payment("10", "1", TODAY.plusDays(1).toString(), "1"), "transferredOn",
            payment("10", "1", today, " "), "operationNumber",
            validPayment().replace("BASIC", "NADA"), "planCode");
        for (var e : payments.entrySet()) {
            assertField(call(POST, subscription(clinic) + "/payments", platform, e.getKey()), e.getValue());
        }
        assertField(call(POST, subscription(clinic) + "/courtesies", platform, courtesy("0", "x")), "days");
        assertField(call(POST, subscription(clinic) + "/courtesies", platform, courtesy("366", "x")), "days");
        assertField(call(POST, subscription(clinic) + "/courtesies", platform, courtesy("5", " ")), "reason");
        assertField(call(PUT, "/platform/plans/BASIC/list-price", platform, "{\"listPrice\":0}"), "listPrice");
        assertField(call(PUT, "/platform/plans/BASIC/list-price", platform, "{\"listPrice\":-5}"), "listPrice");
        call(PUT, "/platform/plans/NADA/list-price", platform, "{\"listPrice\":5}").andExpect(status().isNotFound());
        assertThat(countAsOwner("SELECT count(*) FROM subscription_period WHERE organization_id = " + clinic.orgId())).isZero();
    }

    private static void assertField(ResultActions result, String field) throws Exception {
        result.andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
            .andExpect(jsonPath("$.errors[0].field").value(field));
    }
}
