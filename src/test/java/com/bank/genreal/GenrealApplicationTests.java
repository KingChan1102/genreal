package com.bank.genreal;

import com.bank.genreal.entity.BankTransaction;
import com.bank.genreal.entity.LedgerEntry;
import com.bank.genreal.service.AuditService;
import jakarta.persistence.EntityManager;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

import java.net.*;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;

/** Exercises the HTTP API and its PostgreSQL transaction guarantees. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"bank.schema=genreal_test", "bank.issuer=genreal-test", "bank.audience=genreal-test-api"})
class GenrealApplicationTests {
    @LocalServerPort int port;
    @Autowired JdbcClient db;
    @Autowired EntityManager entityManager;
    @MockitoSpyBean AuditService audit;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.core.env.Environment env;
    private final HttpClient client = HttpClient.newHttpClient();

    record Result(int status, JsonNode body) {
        /** Asserts the expected HTTP status and returns the parsed response. */
        JsonNode expect(int code) {
            assertEquals(code,status,() -> body.path("code").asString("unexpected response"));
            return body;
        }
    }

    /** Sends a JSON API request with optional bearer and idempotency headers. */
    Result send(String path, String token, Object body, String key) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                .header("Content-Type","application/json");
        if (token != null) req.header("Authorization","Bearer " + token);
        if (key != null) req.header("Idempotency-Key",key);
        if (body != null) req.method(path.startsWith("/admin/") ? "PATCH" : "POST",
                HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        var result = client.send(req.build(),HttpResponse.BodyHandlers.ofString());
        return new Result(result.statusCode(),json.readTree(result.body().isBlank() ? "null" : result.body()));
    }

    /** Registers a unique customer and returns its login tokens. */
    JsonNode register() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String password = UUID.randomUUID().toString();
        send("/auth/register",null,Map.of("displayName","Test","email",email,"password",password),null).expect(201);
        return send("/auth/login",null,Map.of("email",email,"password",password),null).expect(200);
    }

    /** Opens a savings account for the supplied access token. */
    JsonNode open(String token) throws Exception {
        return send("/accounts",token,Map.of("type","SAVINGS","currency","INR"),null).expect(201);
    }

    /** Builds an INR amount request body without changing its decimal text. */
    Map<String,String> funds(String value) {
        return Map.of("amount",value,"currency","INR");
    }

    /** Checks access control, token rotation, and replay revocation. */
    @Test
    void sessions() throws Exception {
        send("/customers/me",null,null,null).expect(401);
        var login = register();
        String token = login.get("accessToken").asString();
        send("/customers/me",token,null,null).expect(200);
        send("/customers/me",token + "bad",null,null).expect(401);
        send("/admin/audit-events",token,null,null).expect(403);
        var old = Map.of("refreshToken",login.get("refreshToken"));
        var rotated = send("/auth/refresh",null,old,null).expect(200);
        send("/auth/refresh",null,old,null).expect(401);
        send("/auth/refresh",null,Map.of("refreshToken",rotated.get("refreshToken")),null).expect(401);
    }

    /** Checks ownership, postings, idempotency, recipient privacy, and history. */
    @Test
    void banking() throws Exception {
        String a = register().get("accessToken").asString();
        String b = register().get("accessToken").asString();
        String id = open(a).get("id").asString();
        open(a);
        var recipient = open(b);
        String path = "/accounts/" + id;
        assertEquals(2,send("/accounts",a,null,null).expect(200).get("items").size());
        send(path,b,null,null).expect(404);
        send(path+"/withdrawals",b,funds("1"),"bad").expect(404);
        send(path+"/deposits",a,funds("0.001"),"bad").expect(400);
        send(path+"/deposits",a,funds("100"),null).expect(400);
        var original = send(path+"/deposits",a,funds("100"),"d").expect(201);
        send(path+"/close",a,Map.of(),null).expect(409);
        var transfer = Map.of("sourceAccountId",id,"destinationAccountNumber",recipient.get("accountNumber"),
                "amount","25.00","currency","INR");
        var receipt = send("/transfers",a,transfer,"t").expect(201);
        assertEquals("75.00",receipt.get("accountBalanceAfter").asString());
        assertEquals(original,send(path+"/deposits",a,funds("100.00"),"d").expect(201));
        send(path+"/deposits",a,funds("200"),"d").expect(409);
        String detail = "/transactions/" + receipt.get("transactionId").asString();
        var entry = send(detail,b,null,null).expect(200);
        assertEquals(1,entry.size());
        assertEquals("25.00",entry.get(0).get("balanceAfter").asString());
        String history = path+"/transactions?limit=1";
        String cursor = send(history,a,null,null).expect(200).get("nextCursor").asString();
        assertEquals(original.get("transactionId"),send(history+"&cursor="+cursor,a,null,null)
                .expect(200).get("items").get(0).get("transactionId"));
        send(path+"/transactions",b,null,null).expect(404);
    }

    /** Starts two HTTP operations together and collects both responses. */
    private List<Result> concurrently(Callable<Result> first, Callable<Result> second) throws Exception {
        var gate = new CyclicBarrier(2);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = new ArrayList<Future<Result>>();
            for (var operation : List.of(first, second)) {
                tasks.add(pool.submit(() -> {
                    gate.await(5, TimeUnit.SECONDS);
                    return operation.call();
                }));
            }
            return List.of(tasks.get(0).get(15, TimeUnit.SECONDS), tasks.get(1).get(15, TimeUnit.SECONDS));
        }
    }

    /** Runs two postings against one endpoint with independent request keys. */
    private List<Integer> race(String path, String token, String first, String second) throws Exception {
        var results = concurrently(
                () -> send(path, token, funds("80"), first),
                () -> send(path, token, funds("80"), second));
        return results.stream().map(Result::status).sorted().toList();
    }

    /** Checks that a replay after simultaneous refresh attempts revokes the family. */
    @Test
    void simultaneousRefreshRevokesTheWinningSessionOnReplay() throws Exception {
        var login = register();
        var refresh = Map.of("refreshToken", login.get("refreshToken"));
        var results = concurrently(
                () -> send("/auth/refresh", null, refresh, null),
                () -> send("/auth/refresh", null, refresh, null));
        assertEquals(List.of(200, 401), results.stream().map(Result::status).sorted().toList());
        var winner = results.stream().filter(result -> result.status() == 200).findFirst().orElseThrow();
        var replacement = Map.of("refreshToken", winner.body().get("refreshToken"));
        send("/auth/refresh", null, replacement, null).expect(401);
    }

    /** Checks opposing transfers, statement signs, balances, and replay receipts. */
    @Test
    void oppositeTransfersCommitAndExposeEachOwnersSignedStatement() throws Exception {
        String alice = register().get("accessToken").asString();
        String bob = register().get("accessToken").asString();
        var savings = open(alice);
        var current = open(bob);
        String alicePath = "/accounts/" + savings.get("id").asString();
        String bobPath = "/accounts/" + current.get("id").asString();
        send(alicePath + "/deposits", alice, funds("100"), "initial").expect(201);
        send(bobPath + "/deposits", bob, funds("100"), "initial").expect(201);
        var forward = Map.of("sourceAccountId", savings.get("id"),
                "destinationAccountNumber", current.get("accountNumber"), "amount", "30", "currency", "INR");
        var reverse = Map.of("sourceAccountId", current.get("id"),
                "destinationAccountNumber", savings.get("accountNumber"), "amount", "10", "currency", "INR");

        var results = concurrently(
                () -> send("/transfers", alice, forward, "transfer"),
                () -> send("/transfers", bob, reverse, "transfer"));
        var receipt = results.get(0).expect(201);
        results.get(1).expect(201);
        assertEquals(receipt, send("/transfers", alice, forward, "transfer").expect(201));
        assertEquals("80.00", send(alicePath, alice, null, null).expect(200).get("balance").asString());
        assertEquals("120.00", send(bobPath, bob, null, null).expect(200).get("balance").asString());

        String transfers = alicePath + "/transactions?type=TRANSFER&from=2000-01-01T00:00:00Z";
        var rows = send(transfers, alice, null, null).expect(200).get("items");
        assertEquals(2, rows.size());
        assertEquals(Set.of("-30.00", "10.00"), Set.of(rows.get(0).get("signedAmount").asString(),
                rows.get(1).get("signedAmount").asString()));
    }

    /** Fails after flushing the complete posting to prove that the service owns the commit. */
    @Test
    void failureAfterFlushRollsBackPostingAndAllowsRetry() throws Exception {
        String token = register().get("accessToken").asString();
        String id = open(token).get("id").asString();
        var second = open(token);
        String path = "/accounts/" + id;
        send(path+"/deposits",token,funds("60"),"start").expect(201);
        var transfer = Map.of("sourceAccountId",id,"destinationAccountNumber",second.get("accountNumber"),
                "amount","40","currency","INR");
        UUID actor = UUID.fromString(send("/customers/me", token, null, null).expect(200).get("id").asString());
        UUID source = UUID.fromString(id);
        UUID destination = UUID.fromString(second.get("id").asString());
        AtomicReference<UUID> attemptedId = new AtomicReference<>();

        // Configure the spy behind the proxy. Real HTTP requests still pass through MANDATORY.
        AuditService auditSpy = AopTestUtils.getUltimateTargetObject(audit);
        // Flush sends the pending writes to PostgreSQL. The outer transaction can still roll them back.
        doAnswer(invocation -> {
            invocation.callRealMethod();
            entityManager.flush();
            UUID transactionId = invocation.getArgument(2);
            attemptedId.set(transactionId);
            throw new TransientDataAccessResourceException("Simulated failure before commit");
        }).doCallRealMethod().when(auditSpy).record(eq(actor), eq("TRANSFER"), any(UUID.class));

        send("/transfers", token, transfer, "retry-me").expect(503);
        UUID failed = attemptedId.get();
        assertNotNull(failed);
        assertNull(entityManager.find(BankTransaction.class, failed));
        assertNull(entityManager.find(LedgerEntry.class, new LedgerEntry.Id(failed, source)));
        assertNull(entityManager.find(LedgerEntry.class, new LedgerEntry.Id(failed, destination)));
        assertEquals(0, db.sql("SELECT count(*) FROM audit_events WHERE resource_id = ?")
                .param(failed).query(Integer.class).single());
        assertEquals("60.00", send(path, token, null, null).expect(200).get("balance").asString());
        assertEquals("0.00", send("/accounts/" + destination, token, null, null).expect(200).get("balance").asString());

        var receipt = send("/transfers", token, transfer, "retry-me").expect(201);
        assertEquals("20.00", receipt.get("accountBalanceAfter").asString());
        assertEquals(receipt, send("/transfers", token, transfer, "retry-me").expect(201));
        var entries = send("/transactions/" + receipt.get("transactionId").asString(), token, null, null)
                .expect(200);
        assertEquals(2, entries.size());
        assertEquals("-40.00", entries.get(0).get("signedAmount").asString());
        assertEquals("20.00", entries.get(0).get("balanceAfter").asString());
        assertEquals("40.00", entries.get(1).get("signedAmount").asString());
        assertEquals("40.00", entries.get(1).get("balanceAfter").asString());
        assertEquals("40.00", send("/accounts/" + destination, token, null, null).expect(200).get("balance").asString());
    }

    /** Checks administrative freeze, suspension, closed-account, and role rules. */
    @Test
    void adminAndClosure() throws Exception {
        String admin = register().get("accessToken").asString();
        var adminId = send("/customers/me",admin,null,null).expect(200).get("id").asString();
        try (var connection = java.sql.DriverManager.getConnection(env.getRequiredProperty("spring.datasource.url"),
                env.getRequiredProperty("spring.flyway.user"),env.getRequiredProperty("spring.flyway.password"));
             var stmt = connection.prepareStatement("UPDATE genreal_test.customers SET role='ADMIN' WHERE id=?")) {
            stmt.setObject(1,UUID.fromString(adminId));
            assertEquals(1,stmt.executeUpdate());
        }
        var login = register();
        String token = login.get("accessToken").asString();
        String owner = send("/customers/me",token,null,null).expect(200).get("id").asString();
        String path = "/accounts/" + open(token).get("id").asString();
        send("/admin"+path+"/status",admin,Map.of("status","FROZEN"),null).expect(200);
        send(path+"/deposits",token,funds("10"),"frozen").expect(409);
        send(path+"/deposits",admin,funds("10"),"admin").expect(403);
        send("/admin"+path+"/status",admin,Map.of("status","ACTIVE"),null).expect(200);
        send(path+"/close",token,Map.of(),null).expect(200);
        send("/admin"+path+"/status",admin,Map.of("status","ACTIVE"),null).expect(409);
        send("/admin/customers/"+owner+"/status",admin,Map.of("status","SUSPENDED"),null).expect(200);
        send(path,token,null,null).expect(403);
        send("/auth/refresh",null,Map.of("refreshToken",login.get("refreshToken")),null).expect(401);
        send("/admin/audit-events",admin,null,null).expect(200);
    }

    /** Checks simultaneous retry deduplication and overdraft protection. */
    @Test
    void concurrentPosting() throws Exception {
        String token = register().get("accessToken").asString();
        String path = "/accounts/" + open(token).get("id").asString();
        assertEquals(List.of(201,201),race(path+"/deposits",token,"once","once"));
        send(path+"/deposits",token,funds("20"),"more").expect(201);
        assertEquals(List.of(201,409),race(path+"/withdrawals",token,"w1","w2"));
        assertEquals("20.00",send(path,token,null,null).expect(200).get("balance").asString());
        assertEquals(3,send(path+"/transactions",token,null,null).expect(200).get("items").size());
        assertEquals(0,db.sql("""
            SELECT count(*) FROM accounts a WHERE a.balance <>
              COALESCE((SELECT SUM(signed_amount) FROM ledger_entries WHERE account_id=a.id),0)
            """).query(Integer.class).single());
    }
}
