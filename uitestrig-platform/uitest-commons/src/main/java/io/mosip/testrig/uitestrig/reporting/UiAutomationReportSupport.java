package io.mosip.testrig.uitestrig.reporting;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.testng.ITestResult;
import org.testng.Reporter;

/**
 * Opt-in helpers for UI automation reports. Lives here so a UI suite can reuse it.
 * apitest-commons stays the report engine. EmailableReport.generateReport does not call
 * this class, so API test reports stay unchanged until a UI suite invokes these methods.
 */
public final class UiAutomationReportSupport {

    private UiAutomationReportSupport() {
    }

    /**
     * Logs one UI step in the markup {@code ReportTreeViewEnhancer} already parses.
     * {@code screenshotFileName} is only the file name, resolved as {@code ../snapshot/}.
     */
    public static void logStep(int stepNumber, String name, String description, String screenshotFileName) {
        String src = null;
        if (screenshotFileName != null && !screenshotFileName.isBlank()) {
            String file = screenshotFileName.replace('\\', '/');
            int slash = file.lastIndexOf('/');
            if (slash >= 0) {
                file = file.substring(slash + 1);
            }
            src = "../snapshot/" + file;
        }
        writeStep(stepNumber, name, description, src);
    }

    /**
     * Same as {@link #logStep(int, String, String, String)} but embeds the screenshot bytes,
     * so the single HTML file still shows images after it is uploaded on its own (MinIO, S3).
     */
    public static void logStep(int stepNumber, String name, String description, Path screenshot) {
        String src = null;
        if (screenshot != null && Files.isRegularFile(screenshot)) {
            try {
                String file = screenshot.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                String mime = file.endsWith(".png") ? "image/png" : "image/jpeg";
                src = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(Files.readAllBytes(screenshot));
            } catch (IOException ignored) {
                // The step is still logged without its image.
            }
        }
        writeStep(stepNumber, name, description, src);
    }

    private static void writeStep(int stepNumber, String name, String description, String imageSrc) {
        Reporter.setEscapeHtml(false);
        StringBuilder card = new StringBuilder();
        card.append("<div class='step-capture-card'><div class='step-capture-banner'>STEP ")
                .append(stepNumber)
                .append("</div><div class='step-capture-panel'>")
                .append("<p class='step-capture-line'><span class='step-capture-label'>Step name</span>: ")
                .append("<span class='step-capture-value'>").append(escape(name)).append("</span></p>")
                .append("<p class='step-capture-line'><span class='step-capture-label'>Step description</span>: ")
                .append("<span class='step-capture-value'>").append(escape(description)).append("</span></p>");
        if (imageSrc != null) {
            card.append("<p class='step-capture-line'><img src='").append(escape(imageSrc))
                    .append("' alt='screenshot' style='max-width:920px;width:100%;height:auto;border:1px solid #cbd5e1;border-radius:8px'/></p>");
        }
        card.append("</div></div>");
        Reporter.log(card.toString(), false);
    }

    /**
     * TestNG 7.11 has {@code setEndMillis} but no public {@code setStartMillis}.
     * Writing the private field keeps the scenario duration positive.
     */
    public static void applyTiming(ITestResult result, long startMillis, long endMillis) {
        if (result == null || startMillis <= 0 || endMillis < startMillis) {
            return;
        }
        try {
            result.getClass().getMethod("setEndMillis", long.class).invoke(result, endMillis);
        } catch (ReflectiveOperationException ignored) {
            setField(result, "m_endMillis", endMillis);
        }
        try {
            result.getClass().getMethod("setStartMillis", long.class).invoke(result, startMillis);
        } catch (ReflectiveOperationException ignored) {
            setField(result, "m_startMillis", startMillis);
        }
    }

    /**
     * Adjusts an already written emailable HTML for a UI suite: registration wording,
     * equal status squares, execution order, and the Show steps click.
     */
    public static void adaptReport(Path reportFile, List<String> executionOrder, Long suiteDurationMillis)
            throws java.io.IOException {
        if (reportFile == null || !Files.isRegularFile(reportFile)) {
            return;
        }
        String html = Files.readString(reportFile, StandardCharsets.UTF_8);
        html = html.replace("API Test Report", "Registration Test Report");
        html = html.replace(
                "API test executed and the response matched the expected result.",
                "Registration scenario completed and the expected result was reached.");
        html = html.replace(
                "API test executed but the response failed validation or an exception was thrown.",
                "Registration scenario ran but failed or threw an exception.");
        html = html.replace(
                "API test skipped because it is tagged as a known issue.",
                "Scenario skipped because it is tagged as a known issue.");
        html = html.replace(
                "API test skipped because a prerequisite failed or the test could not be executed.",
                "Scenario skipped because a prerequisite failed or it could not be executed.");
        html = html.replace(
                "API test skipped because the feature is not supported or the service is not deployed.",
                "Scenario skipped because the feature is not supported.");
        html = replaceSquares(html);
        html = removeSummary(html);
        html = nameScenarios(html);
        if (!html.contains(".status-sq{")) {
            html = html.replace("</head>", STATUS_CSS + "</head>");
        }
        if (executionOrder != null && !executionOrder.isEmpty() && !html.contains("var order=")) {
            html = html.replace("</body>", orderScript(executionOrder) + "</body>");
        }
        if (!html.contains("tree-steps-summary').forEach")) {
            html = html.replace("</body>", SHOW_STEPS_SCRIPT + "</body>");
        }
        if (suiteDurationMillis != null && suiteDurationMillis > 0) {
            html = html.replace(">00:00:01</td></tr></table><section class=\"runtime-panel\"",
                    ">" + formatDuration(suiteDurationMillis) + "</td></tr></table><section class=\"runtime-panel\"");
        }
        Files.writeString(reportFile, html, StandardCharsets.UTF_8);
    }

    private static final Pattern SCENARIO_FOLD = Pattern.compile(
            "(<h3 id=\"m\\d+\" class=\"scenario-anchor\">)(.*?)(</h3><div class=\"scenario-fold-body\" hidden></div>"
                    + "<script type=\"application/gzip\" class=\"scenario-fold-src\">)([A-Za-z0-9+/=\\s]+)(</script>)",
            Pattern.DOTALL);
    private static final Pattern TESTCASE_NAME = Pattern.compile(
            "<th>Testcase Name</th></tr><tr class=\"param stripe\"><td>(.*?)</td>", Pattern.DOTALL);

    /**
     * Without a TestCaseDTO parameter the commons heading is "UNKNOWN # UNKNOWN". Scenario bodies
     * are gzip-packed by ReportTreeViewEnhancer, so they are unpacked, renamed, and packed again.
     */
    private static String nameScenarios(String html) {
        Matcher matcher = SCENARIO_FOLD.matcher(html);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String replacement = matcher.group(0);
            try {
                String body = gunzip(Base64.getMimeDecoder().decode(matcher.group(4)));
                body = body.replace("</td><tr class=\"param\"><th>Class Name</th>",
                        "</td></tr><tr class=\"param\"><th>Class Name</th>");
                Matcher name = TESTCASE_NAME.matcher(body);
                String title = name.find() ? name.group(1) : matcher.group(2);
                replacement = matcher.group(1) + title + matcher.group(3)
                        + Base64.getEncoder().encodeToString(gzip(body)) + matcher.group(5);
            } catch (IOException | IllegalArgumentException ignored) {
                // Keep the commons scenario body as written.
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String gunzip(byte[] packed) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static byte[] gzip(String text) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return bytes.toByteArray();
    }

    private static String removeSummary(String html) {
        html = html.replaceAll(
                "(?s)<tr><td colspan='7' class=\"exec-separator\"></td></tr><tr id=\"report-exec-summary\">.*?</tr></table><section class=\"runtime-panel\"",
                "</table><section class=\"runtime-panel\"");
        html = html.replaceAll(
                "(?s)<li class=\"tree-item depth-0\" role=\"none\"><a class=\"tree-link root-link\" href=\"#report-exec-summary\".*?</li>",
                "");
        return html;
    }

    private static String replaceSquares(String html) {
        html = html.replace("&#9989;", square("pass"));
        html = html.replace("&#10060;", square("fail"));
        html = html.replace("&#9888;", square("known"));
        html = html.replace("&#9193;", square("skip"));
        html = html.replace("&#128683;", square("ignore"));
        html = html.replace("&#128202; ", "").replace("&#128202;", "");
        html = html.replace("&#9201; ", "").replace("&#9201;", "");
        return html;
    }

    private static String square(String kind) {
        return "<span class=\"status-sq status-sq--" + kind + "\" aria-hidden=\"true\"></span>";
    }

    private static String formatDuration(long millis) {
        long seconds = Math.max(0, millis / 1000);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        return String.format("%02d:%02d:%02d", hours, minutes, secs);
    }

    private static String orderScript(List<String> executionOrder) {
        StringBuilder names = new StringBuilder("[");
        for (int i = 0; i < executionOrder.size(); i++) {
            if (i > 0) {
                names.append(',');
            }
            names.append('"').append(escapeJs(executionOrder.get(i))).append('"');
        }
        names.append(']');
        return "<script>(function(){var order=" + names
                + ";function index(name){var i=order.indexOf(name);return i<0?9999:i;}"
                + "var nodes=[].slice.call(document.querySelectorAll('li.tree-scenario-node'));"
                + "if(nodes.length){var parent=nodes[0].parentNode;nodes.sort(function(a,b){return index(a.getAttribute('data-name'))-index(b.getAttribute('data-name'));});"
                + "nodes.forEach(function(node){parent.appendChild(node);});}"
                + "var cards=[].slice.call(document.querySelectorAll('.report-main .scenario-detail-card'));"
                + "if(cards.length){var cardParent=cards[0].parentNode;cards.sort(function(a,b){var ah=a.querySelector('h3'),bh=b.querySelector('h3');"
                + "return index(ah?ah.textContent.trim():'')-index(bh?bh.textContent.trim():'');});"
                + "cards.forEach(function(card){cardParent.appendChild(card);});}"
                + "})();</script>";
    }

    private static final String SHOW_STEPS_SCRIPT = "<script>document.querySelectorAll('summary.tree-steps-summary').forEach(function(summary){summary.addEventListener('click',function(event){event.stopPropagation();});});</script>";

    private static final String STATUS_CSS = "<style>"
            + ".status-sq,.report-main table.report-exec-table .status-sq{"
            + "display:inline-block !important;width:12px !important;height:12px !important;"
            + "min-width:12px !important;min-height:12px !important;max-width:12px !important;max-height:12px !important;"
            + "flex:0 0 12px !important;padding:0 !important;margin:0 !important;border:0 !important;"
            + "border-radius:2px !important;box-sizing:border-box !important;line-height:0 !important;"
            + "font-size:0 !important;vertical-align:middle !important;overflow:hidden !important}"
            + ".status-sq--pass{background:#14b86a !important}.status-sq--fail{background:#f25559 !important}"
            + ".status-sq--known{background:#fec40d !important}.status-sq--skip{background:#3b82f6 !important}"
            + ".status-sq--ignore{background:#ff9424 !important}"
            + ".report-main table.report-exec-table .exec-legend-ico{"
            + "display:flex !important;align-items:center !important;justify-content:center !important;"
            + "width:12px !important;height:12px !important;min-width:12px !important;min-height:12px !important;"
            + "padding:0 !important;margin-top:3px !important;line-height:0 !important;font-size:0 !important}"
            + ".exec-stats-header-row .status-sq{margin-right:6px !important}"
            + "</style>";

    private static void setField(ITestResult result, String name, long value) {
        try {
            Field field = result.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.setLong(result, value);
        } catch (ReflectiveOperationException ignored) {
            // Leave the TestNG clock when this runtime hides the field.
        }
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String escapeJs(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
