package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class McpProtocolTest {
    private final McpTool echo = new McpTool("echo", "Echoes", new JsonObject(), a -> a.string("text"));
    private final McpTool broken = new McpTool("broken", "Fails", new JsonObject(), a -> {
        throw new IllegalStateException("secret");
    });
    private final McpProtocol protocol = new McpProtocol("Test", "1.0", List.of(echo, broken), NOPLogger.NOP_LOGGER);

    private JsonObject send(String body) {
        Optional<String> response = protocol.handle(body);
        assertThat(response).isPresent();
        return JsonParser.parseString(response.get()).getAsJsonObject();
    }

    @Test
    void initialize_whenVersionSupported_thenEchoesItAndAdvertisesTools() {
        // arrange
        String request = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-03-26\"}}";
        // act
        JsonObject response = send(request);
        // assert
        JsonObject result = response.getAsJsonObject("result");
        assertThat(response.get("id").getAsInt()).isEqualTo(1);
        assertThat(result.get("protocolVersion").getAsString()).isEqualTo("2025-03-26");
        assertThat(result.getAsJsonObject("capabilities").has("tools")).isTrue();
        assertThat(result.getAsJsonObject("serverInfo").get("name").getAsString()).isEqualTo("Test");
    }

    @Test
    void initialize_whenVersionUnknown_thenAnswersWithLatestSupported() {
        // arrange
        String request = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"1999-01-01\"}}";
        // act
        JsonObject response = send(request);
        // assert
        assertThat(response.getAsJsonObject("result").get("protocolVersion").getAsString()).isEqualTo("2025-11-25");
    }

    @Test
    void handle_whenNotification_thenNoResponse() {
        // arrange
        String notification = "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}";
        // act
        Optional<String> response = protocol.handle(notification);
        // assert
        assertThat(response).isEmpty();
    }

    @Test
    void toolsList_whenCalled_thenListsTools() {
        // arrange
        String request = "{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"method\":\"tools/list\"}";
        // act
        JsonObject response = send(request);
        // assert
        assertThat(response.get("id").getAsString()).isEqualTo("a");
        assertThat(response.getAsJsonObject("result").getAsJsonArray("tools")).hasSize(2);
    }

    @Test
    void toolsCall_whenToolSucceeds_thenReturnsTextContent() {
        // arrange
        String request = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\",\"arguments\":{\"text\":\"hi\"}}}";
        // act
        JsonObject result = send(request).getAsJsonObject("result");
        // assert
        assertThat(result.get("isError").getAsBoolean()).isFalse();
        assertThat(result.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString()).isEqualTo("hi");
    }

    @Test
    void toolsCall_whenArgumentInvalid_thenReturnsToolErrorWithMessage() {
        // arrange
        String request = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\",\"arguments\":{}}}";
        // act
        JsonObject result = send(request).getAsJsonObject("result");
        // assert
        assertThat(result.get("isError").getAsBoolean()).isTrue();
        assertThat(result.toString()).contains("'text' must be a string");
    }

    @Test
    void toolsCall_whenToolCrashes_thenHidesDetails() {
        // arrange
        String request = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"broken\"}}";
        // act
        JsonObject result = send(request).getAsJsonObject("result");
        // assert
        assertThat(result.get("isError").getAsBoolean()).isTrue();
        assertThat(result.toString()).doesNotContain("secret");
    }

    @Test
    void toolsCall_whenToolUnknown_thenReturnsInvalidParams() {
        // arrange
        String request = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"nope\"}}";
        // act
        JsonObject response = send(request);
        // assert
        assertThat(response.getAsJsonObject("error").get("code").getAsInt()).isEqualTo(-32602);
    }

    @Test
    void handle_whenMethodUnknown_thenReturnsMethodNotFound() {
        // arrange
        String request = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"resources/list\"}";
        // act
        JsonObject response = send(request);
        // assert
        assertThat(response.getAsJsonObject("error").get("code").getAsInt()).isEqualTo(-32601);
    }

    @Test
    void handle_whenBodyIsNotJson_thenReturnsParseError() {
        // arrange
        String body = "{nope";
        // act
        JsonObject response = send(body);
        // assert
        assertThat(response.getAsJsonObject("error").get("code").getAsInt()).isEqualTo(-32700);
        assertThat(response.get("id").isJsonNull()).isTrue();
    }

    @Test
    void handle_whenBatch_thenReturnsInvalidRequest() {
        // arrange
        String body = "[{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}]";
        // act
        JsonObject response = send(body);
        // assert
        assertThat(response.getAsJsonObject("error").get("code").getAsInt()).isEqualTo(-32600);
    }
}
