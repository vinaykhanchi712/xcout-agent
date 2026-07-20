package io.xcout.agent.scanner;

import io.xcout.agent.config.XcoutAgentProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Reads the service documentation file (default: xcout-docs.md) from the working directory
 * and computes a SHA-256 checksum of its content.
 *
 * The server stores the checksum on the ServiceNode and skips writing the description
 * when the checksum is unchanged — so re-deployments with an unmodified doc file
 * produce no Neo4j write and no unnecessary context updates for the chatbot.
 */
public class DocFileReader {

    private static final Logger log = LoggerFactory.getLogger(DocFileReader.class);

    private final XcoutAgentProperties props;

    public DocFileReader(XcoutAgentProperties props) {
        this.props = props;
    }

    /** Returns null if the file doesn't exist or is blank. */
    public DocResult read() {
        Path docPath = Path.of(props.getDocFile());
        if (!Files.exists(docPath)) {
            return null;
        }
        try {
            String content = Files.readString(docPath).strip();
            if (content.isBlank()) return null;
            String checksum = sha256(content);
            log.info("[xcout-agent] Doc file: {} ({} chars, sha256={}…)", docPath.toAbsolutePath(), content.length(), checksum.substring(0, 8));
            return new DocResult(content, checksum);
        } catch (IOException e) {
            log.warn("[xcout-agent] Could not read doc file {}: {}", docPath.toAbsolutePath(), e.getMessage());
            return null;
        }
    }

    private static String sha256(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public record DocResult(String content, String checksum) {}
}
