package com.startup.social.it;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.converter.SimpleMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import tools.jackson.databind.JsonNode;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Canlı konum, gerçek WebSocket bağlantısıyla: sürücü gönderir, yalnızca o seferin yolcusu görür. */
class LiveLocationIT extends TransportScenario {

    private final List<StompSession> sessions = new ArrayList<>();

    @AfterEach
    void hangUp() {
        sessions.stream().filter(StompSession::isConnected).forEach(StompSession::disconnect);
    }

    @Test
    void thePassengerSeesTheCarAndAStrangerDoesNot() throws Exception {
        Driver driver = driverWithActiveTrip(2);
        String passenger = subscribedPassenger();
        approvedRide(driver, passenger);
        long tripId = trips.findAll().stream().filter(trip -> trip.getDriver().getId().equals(driver.userId())).findFirst().orElseThrow().getId();
        String topic = "/topic/trip/" + tripId + "/location";

        BlockingQueue<String> seen = listen(connect(passenger), topic);
        BlockingQueue<String> stranger = listen(connect(subscribedPassenger()), topic);
        StompSession wheel = connect(driver.token());

        // Abonelik sunucuya ulaşana kadar sürücü göndermeye devam eder (gerçekte de öyle)
        String message = null;
        for (int i = 0; i < 20 && message == null; i++) {
            send(wheel, tripId, "{\"latitude\":38.5,\"longitude\":27.16,\"offRoute\":true}");
            message = seen.poll(500, TimeUnit.MILLISECONDS);
        }
        assertNotNull(message, "yolcuya konum ulaşmadı");
        JsonNode location = JSON.readTree(message);
        assertEquals(38.5, location.path("latitude").asDouble());
        assertEquals(tripId, location.path("tripId").asLong());
        assertFalse(location.path("offRoute").asBoolean(), "uyarıyı yalnızca sunucu verir");
        assertNull(stranger.poll(1, TimeUnit.SECONDS), "yabancı konumu görmemeli");

        // Yolcu, sürücünün yerine konum gönderemez
        seen.clear();
        send(connect(passenger), tripId, "{\"latitude\":1.0,\"longitude\":1.0}");
        for (String other = seen.poll(2, TimeUnit.SECONDS); other != null; other = seen.poll(1, TimeUnit.SECONDS)) {
            assertEquals(38.5, JSON.readTree(other).path("latitude").asDouble());
        }
    }

    private static void send(StompSession session, long tripId, String json) {
        StompHeaders headers = new StompHeaders();
        headers.setDestination("/app/trip/" + tripId + "/location");
        headers.setContentType(MimeTypeUtils.APPLICATION_JSON);
        session.send(headers, json.getBytes(StandardCharsets.UTF_8));
    }

    private StompSession connect(String token) throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new SimpleMessageConverter());
        StompHeaders headers = new StompHeaders();
        headers.add("Authorization", "Bearer " + token);
        StompSession session = client.connectAsync("ws://localhost:" + port + "/ws/websocket", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() { }).get(10, TimeUnit.SECONDS);
        sessions.add(session);
        return session;
    }

    private static BlockingQueue<String> listen(StompSession session, String topic) {
        BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        session.subscribe(topic, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                messages.add(new String((byte[]) payload, StandardCharsets.UTF_8));
            }
        });
        return messages;
    }
}
