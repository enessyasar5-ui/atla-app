package com.startup.social.it;

import com.startup.social.entity.User;
import com.startup.social.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Şirkete yalnızca geçerli davet koduyla girilir; kod sınırlıdır, iptal edilir ve ayrılan kişi hakkını kaybeder. */
class CompanyInviteIT extends ApiIT {

    @Autowired
    private UserRepository users;
    @Autowired
    private JdbcTemplate sql;

    private String admin;
    private long companyId;

    @BeforeEach
    void companyWithAdmin() {
        String email = registerFreshUser();
        User user = users.findByEmail(email).orElseThrow();
        user.setRole("ADMIN");
        users.save(user);
        admin = loginToken(email, "Test-Password-123");
        Response company = call("POST", "/api/admin/companies", admin, Map.of("name", "IT " + UUID.randomUUID()));
        assertEquals(200, company.status(), company.raw());
        companyId = company.body().path("id").asLong();
    }

    @Test
    void parallelGuessesDoNotGetAroundTheLimit() {
        String user = newUser();
        List<CompletableFuture<Response>> calls = java.util.stream.IntStream.range(0, 40)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> join(user, "YANLIS" + i), task -> new Thread(task).start())).toList();
        long checked = calls.stream().map(CompletableFuture::join).filter(answer -> answer.status() == 400).count();
        assertTrue(checked <= 10, checked + " kod denendi, sınır 10");
    }

    @Test
    void theCodeOpensTheCompanyAndNothingElseDoes() {
        String user = newUser();
        assertEquals(403, companyMode(user).status());

        // Elle yazarken küçük harf, boşluk ya da tire sorun olmasın
        String code = invite(1, 7).path("code").asString();
        assertTrue(code.matches("[A-HJKMNP-Z2-9]{8}"), code);
        Response joined = join(user, code.substring(0, 4).toLowerCase() + " - " + code.substring(4));
        assertEquals(200, joined.status(), joined.raw());

        assertEquals(companyId, call("GET", "/api/me", user, null).body().path("companyId").asLong());
        assertEquals(200, companyMode(user).status());
        assertProblem(409, "ALREADY_MEMBER", join(user, code));
    }

    @Test
    void usedUpRevokedExpiredAndUnknownCodesLookTheSame() {
        JsonNode usedUp = invite(1, 7);
        assertEquals(200, join(newUser(), usedUp.path("code").asString()).status());
        JsonNode revoked = invite(5, 7);
        assertFalse(call("DELETE", "/api/admin/company-invites/" + revoked.path("id").asLong(), admin, null).body().path("usable").asBoolean());
        JsonNode expired = invite(5, 7);
        sql.update("update company_invites set expires_at = now() - interval 2 day where id = ?", expired.path("id").asLong());

        String user = newUser();
        List<String> answers = new ArrayList<>();
        for (String code : List.of(usedUp.path("code").asString(), revoked.path("code").asString(), expired.path("code").asString(), "ABCDEFGH", "")) {
            Response answer = join(user, code);
            assertProblem(400, "INVITE_INVALID", answer);
            answers.add(answer.body().path("message").asString());
        }
        assertEquals(1, answers.stream().distinct().count(), "kod deneyen biri hangi kodun var olduğunu öğrenmemeli");
    }

    @Test
    void theLastUseGoesToOnePerson() {
        String code = invite(1, 7).path("code").asString();
        List<String> people = List.of(newUser(), newUser(), newUser(), newUser(), newUser());
        List<CompletableFuture<Response>> calls = people.stream()
                .map(person -> CompletableFuture.supplyAsync(() -> join(person, code))).toList();
        assertEquals(1, calls.stream().map(CompletableFuture::join).filter(answer -> answer.status() == 200).count());
        assertEquals(1, call("GET", "/api/admin/companies/" + companyId + "/members", admin, null).body().size());
    }

    @Test
    void onePersonCannotEnterTwoCompaniesAtTheSameMoment() {
        String user = newUser();
        List<String> codes = List.of(invite(5, 7).path("code").asString(), invite(5, 7).path("code").asString(), invite(5, 7).path("code").asString());
        List<CompletableFuture<Response>> calls = codes.stream()
                .map(code -> CompletableFuture.supplyAsync(() -> join(user, code))).toList();
        assertEquals(1, calls.stream().map(CompletableFuture::join).filter(answer -> answer.status() == 200).count());
    }

    @Test
    void guessingCodesIsStopped() {
        String user = newUser();
        int last = 0;
        for (int i = 0; i < 11; i++) {
            last = join(user, "WRNG" + (2000 + i)).status();
        }
        assertEquals(429, last);
        assertEquals(429, join(user, invite(5, 7).path("code").asString()).status(), "kilitliyken doğru kod da beklemeli");
    }

    @Test
    void whoLeavesTheCompanyLosesTheAccess() {
        String user = newUser();
        assertEquals(200, join(user, invite(1, 7).path("code").asString()).status());
        assertEquals(200, companyMode(user).status());
        JsonNode member = call("GET", "/api/admin/companies/" + companyId + "/members", admin, null).body().get(0);
        assertFalse(member.toString().contains("@"), "üye listesinde e-posta yok");

        assertEquals(204, call("DELETE", "/api/admin/companies/" + companyId + "/members/" + member.path("userId").asLong(), admin, null).status());

        JsonNode me = call("GET", "/api/me", user, null).body();
        assertEquals("INDIVIDUAL", me.path("activeContext").asString());
        assertTrue(me.path("companyId").isNull());
        assertEquals(403, companyMode(user).status());
        assertEquals(200, join(user, invite(1, 7).path("code").asString()).status(), "yeni kodla geri dönebilir");
    }

    @Test
    void onlyAdminsManageCompanies() {
        String user = newUser();
        assertEquals(403, call("POST", "/api/admin/companies", user, Map.of("name", "Benim")).status());
        assertEquals(403, call("POST", "/api/admin/companies/" + companyId + "/invites", user, Map.of()).status());
        assertEquals(403, call("GET", "/api/admin/companies/" + companyId + "/members", user, null).status());
        assertEquals(401, call("POST", "/api/company/join", null, Map.of("code", "ABCDEFGH")).status());
        assertEquals(400, call("POST", "/api/admin/companies/" + companyId + "/invites", admin, Map.of("maxUses", 0)).status());
        assertEquals(400, call("POST", "/api/admin/companies/" + companyId + "/invites", admin, Map.of("validDays", 5000)).status());
    }

    private JsonNode invite(int maxUses, int validDays) {
        Response invite = call("POST", "/api/admin/companies/" + companyId + "/invites", admin, Map.of("maxUses", maxUses, "validDays", validDays));
        assertEquals(200, invite.status(), invite.raw());
        return invite.body();
    }

    private Response join(String token, String code) {
        return call("POST", "/api/company/join", token, Map.of("code", code));
    }

    private Response companyMode(String token) {
        return call("PATCH", "/api/me/context", token, Map.of("activeContext", "COMPANY"));
    }

    private String newUser() {
        return loginToken(registerFreshUser(), "Test-Password-123");
    }

    private Response call(String method, String path, String token, Object body) {
        return send(method, path, token, body, Map.of());
    }

    private static void assertProblem(int status, String code, Response response) {
        assertEquals(status, response.status(), response.raw());
        assertEquals(code, response.code());
    }
}
