package com.ems.gateway;

import org.springframework.test.context.DynamicPropertyRegistry;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.Base64;

// A new self-signed certificate for localhost in every test run, so that no
// private key has to be stored in the project
public final class TestCertificate {

    private static final String PASSWORD = "only-for-tests";

    public static final X509Certificate CERTIFICATE;

    private static final Path CERTIFICATE_FILE;
    private static final Path KEY_FILE;

    static {
        try {
            Path folder = Files.createTempDirectory("gateway-test");
            Path store = folder.resolve("test.p12");

            new ProcessBuilder(
                    Path.of(System.getProperty("java.home"), "bin", "keytool")
                            .toString(),
                    "-genkeypair", "-alias", "test", "-keyalg", "RSA",
                    "-keysize", "2048", "-dname", "CN=localhost",
                    "-ext", "san=dns:localhost,ip:127.0.0.1",
                    "-validity", "1", "-storetype", "PKCS12",
                    "-keystore", store.toString(), "-storepass", PASSWORD)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start().waitFor();

            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(store)) {
                keyStore.load(in, PASSWORD.toCharArray());
            }

            CERTIFICATE = (X509Certificate) keyStore.getCertificate("test");
            CERTIFICATE_FILE = pem(folder, "CERTIFICATE",
                    CERTIFICATE.getEncoded());
            KEY_FILE = pem(folder, "PRIVATE KEY", keyStore
                    .getKey("test", PASSWORD.toCharArray()).getEncoded());

            for (Path file : new Path[]{
                    folder, store, CERTIFICATE_FILE, KEY_FILE}) {
                file.toFile().deleteOnExit();
            }
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private TestCertificate() {
    }

    public static void register(DynamicPropertyRegistry registry) {
        registry.add("TLS_CERTIFICATE", () -> CERTIFICATE_FILE.toUri());
        registry.add("TLS_PRIVATE_KEY", () -> KEY_FILE.toUri());
    }

    private static Path pem(Path folder, String type, byte[] content)
            throws Exception {
        return Files.writeString(folder.resolve(type.replace(' ', '-')),
                "-----BEGIN " + type + "-----\n"
                        + Base64.getMimeEncoder().encodeToString(content)
                        + "\n-----END " + type + "-----\n");
    }
}
