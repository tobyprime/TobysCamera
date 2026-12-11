package dev.tobyscamera.fabric;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class LanguageResourcesTest {
    @Test
    void providesEnglishAndSimplifiedChineseCameraInterfaceTranslations() throws Exception {
        assertLanguageContains("assets/tobyscamera/lang/en_us.json", "tobyscamera.viewfinder.hint");
        assertLanguageContains("assets/tobyscamera/lang/zh_cn.json", "tobyscamera.viewfinder.hint");
    }

    @Test
    void labelsPhotoPreviewActionsForPrintingAndResolution() throws Exception {
        assertLanguageContainsText("assets/tobyscamera/lang/en_us.json", "\"tobyscamera.preview.use_photo\": \"Print photo\"");
        assertLanguageContainsText("assets/tobyscamera/lang/en_us.json", "\"tobyscamera.preview.resolution\": \"Resolution %sx\"");
        assertLanguageContainsText("assets/tobyscamera/lang/zh_cn.json", "\"tobyscamera.preview.use_photo\": \"\\u6253\\u5370\\u7167\\u7247\"");
        assertLanguageContainsText("assets/tobyscamera/lang/zh_cn.json", "\"tobyscamera.preview.resolution\": \"\\u5206\\u8fa8\\u7387 %sx\"");
    }

    @Test
    void viewfinderHintShowsRightClickCloseWithoutEsc() throws Exception {
        assertLanguageContainsText("assets/tobyscamera/lang/en_us.json", "[Right Mouse] close");
        assertLanguageContainsText("assets/tobyscamera/lang/zh_cn.json", "[\\u53f3\\u952e] \\u5173\\u95ed");
        assertLanguageDoesNotContainText("assets/tobyscamera/lang/en_us.json", "[Esc] close");
        assertLanguageDoesNotContainText("assets/tobyscamera/lang/zh_cn.json", "[Esc]");
    }

    private static void assertLanguageContains(String resource, String key) throws Exception {
        assertLanguageContainsText(resource, '"' + key + '"');
    }

    private static void assertLanguageContainsText(String resource, String text) throws Exception {
        assertTrue(readResource(resource).contains(text));
    }

    private static void assertLanguageDoesNotContainText(String resource, String text) throws Exception {
        assertFalse(readResource(resource).contains(text));
    }

    private static String readResource(String resource) throws Exception {
        try (InputStream input = LanguageResourcesTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertTrue(input != null, () -> "missing language resource " + resource);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void englishAndSimplifiedChineseDefineTheSameKeys() throws Exception {
        java.util.Set<String> english = keys("assets/tobyscamera/lang/en_us.json");
        java.util.Set<String> chinese = keys("assets/tobyscamera/lang/zh_cn.json");

        org.junit.jupiter.api.Assertions.assertEquals(chinese, english);
    }

    @Test
    void containsTheFinalisedPlayerMessages() throws Exception {
        String chinese = readResource("assets/tobyscamera/lang/zh_cn.json");
        String english = readResource("assets/tobyscamera/lang/en_us.json");
        for (String entry : new String[] {
                "\"tobyscamera.message.server_unsupported\": \"当前服务器未启用相机插件，无法冲印照片\"",
                "\"tobyscamera.message.no_film\": \"相机里没有胶卷了，请先装填胶卷\"",
                "\"tobyscamera.message.upload_timeout\": \"照片上传超时，请稍后重试\"",
                "\"tobyscamera.message.upload_rejected\": \"照片上传被拒绝：%s\"",
                "\"tobyscamera.message.rate_limited\": \"拍照太频繁了，请 %.1f 秒后再试\"",
                "\"tobyscamera.message.protocol_mismatch\": \"相机协议版本与服务器不匹配，请更新客户端模组\"",
                "\"tobyscamera.message.capture_failed\": \"拍照处理失败，请重试\"",
                "\"tobyscamera.hud.maps\": \"%d×%d 地图\"",
                "\"tobyscamera.hud.no_film_required\": \"无需胶卷\"",
                "\"tobyscamera.hud.film_shots\": \"胶卷 %d 张\"",
                "\"tobyscamera.hud.max_grid\": \"最大 %d×%d\""}) {
            assertTrue(chinese.contains(entry), entry);
        }
        for (String entry : new String[] {
                "\"tobyscamera.message.server_unsupported\": \"This server does not have the TobysCamera plugin enabled\"",
                "\"tobyscamera.message.no_film\": \"Out of film! Load film before taking a photo\"",
                "\"tobyscamera.message.upload_timeout\": \"Photo upload timed out, please try again\"",
                "\"tobyscamera.message.upload_rejected\": \"Photo upload rejected: %s\"",
                "\"tobyscamera.message.rate_limited\": \"Please wait %.1fs before taking another photo\"",
                "\"tobyscamera.message.protocol_mismatch\": \"TobysCamera protocol mismatch, please update your client mod\"",
                "\"tobyscamera.message.capture_failed\": \"Failed to process photo, please try again\"",
                "\"tobyscamera.hud.maps\": \"%d×%d maps\"",
                "\"tobyscamera.hud.no_film_required\": \"no film required\"",
                "\"tobyscamera.hud.film_shots\": \"%d film left\"",
                "\"tobyscamera.hud.max_grid\": \"max %d×%d\""}) {
            assertTrue(english.contains(entry), entry);
        }
    }

    private static java.util.Set<String> keys(String resource) throws Exception {
        java.util.Set<String> keys = new java.util.TreeSet<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("^\\s*\"([^\"]+)\"\\s*:", java.util.regex.Pattern.MULTILINE)
                .matcher(readResource(resource));
        while (matcher.find()) keys.add(matcher.group(1));
        return keys;
    }
}
