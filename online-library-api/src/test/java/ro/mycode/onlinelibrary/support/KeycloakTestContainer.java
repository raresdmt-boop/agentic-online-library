package ro.mycode.onlinelibrary.support;

import java.time.Duration;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

public final class KeycloakTestContainer {

    private static final int HTTP_PORT = 8080;
    private static GenericContainer<?> container;

    private KeycloakTestContainer() {
    }

    public static synchronized void ensureStarted() {
        if (container != null) {
            return;
        }
        GenericContainer<?> keycloak = new GenericContainer<>("quay.io/keycloak/keycloak:26.4")
                .withCommand("start-dev", "--import-realm")
                .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
                .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin")
                .withCopyFileToContainer(MountableFile.forClasspathResource("keycloak/online-library-test-realm.json"),
                        "/opt/keycloak/data/import/online-library-realm.json")
                .withExposedPorts(HTTP_PORT)
                .waitingFor(Wait.forHttp("/realms/online-library").forPort(HTTP_PORT).forStatusCode(200))
                .withStartupTimeout(Duration.ofMinutes(3));
        keycloak.start();
        container = keycloak;
    }

    public static String baseUri() {
        ensureStarted();
        return "http://" + container.getHost() + ":" + container.getMappedPort(HTTP_PORT);
    }

    public static String issuerUri() {
        return baseUri() + "/realms/online-library";
    }

    public static String jwkSetUri() {
        return issuerUri() + "/protocol/openid-connect/certs";
    }
}
