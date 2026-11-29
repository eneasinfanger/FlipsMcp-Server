package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import static org.assertj.core.api.Assertions.assertThat;

class PngImageTest {
    @Test
    void encode_whenScaled_thenEveryCellIsASquareOfItsColor() throws IOException {
        // arrange
        int[] colors = {0xFF0000, 0x00FF00, 0x0000FF, 0xFFFFFF};
        // act
        byte[] png = PngImage.encode(colors, 2, 2, 3);
        // assert
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(image.getWidth()).isEqualTo(6);
        assertThat(image.getHeight()).isEqualTo(6);
        assertThat(image.getRGB(0, 0) & 0xFFFFFF).isEqualTo(0xFF0000);
        assertThat(image.getRGB(5, 2) & 0xFFFFFF).isEqualTo(0x00FF00);
        assertThat(image.getRGB(1, 4) & 0xFFFFFF).isEqualTo(0x0000FF);
    }

    @Test
    void shade_whenFactorAboveOne_thenClampsEachChannel() {
        // arrange
        int color = 0x80C0FF;
        // act
        int shaded = PngImage.shade(color, 2.0);
        // assert
        assertThat(shaded).isEqualTo(0xFFFFFF);
    }

    @Test
    void slope_whenHigherEqualOrLowerThanTheNorth_thenLighterToDarker() {
        // arrange
        // act
        double higher = PngImage.slope(70, 65);
        double equal = PngImage.slope(70, 70);
        double lower = PngImage.slope(65, 70);
        // assert
        assertThat(higher).isGreaterThan(equal);
        assertThat(equal).isGreaterThan(lower);
    }

    @Test
    void handle_whenAnImageTool_thenReturnsTextAndImageContent() {
        // arrange
        McpTool tool = McpTool.image("pic", "A picture", new JsonObject(),
            a -> new McpTool.ImageResult("legend", new byte[] {1, 2, 3}));
        McpProtocol protocol = new McpProtocol("Test", "1.0", List.of(tool), NOPLogger.NOP_LOGGER);
        String request = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"pic\"}}";
        // act
        String response = protocol.handle(request).orElseThrow();
        // assert
        JsonObject result = JsonParser.parseString(response).getAsJsonObject().getAsJsonObject("result");
        assertThat(result.getAsJsonArray("content")).hasSize(2);
        assertThat(result.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString())
            .isEqualTo("legend");
        JsonObject image = result.getAsJsonArray("content").get(1).getAsJsonObject();
        assertThat(image.get("type").getAsString()).isEqualTo("image");
        assertThat(image.get("mimeType").getAsString()).isEqualTo("image/png");
        assertThat(Base64.getDecoder().decode(image.get("data").getAsString())).containsExactly(1, 2, 3);
    }
}
