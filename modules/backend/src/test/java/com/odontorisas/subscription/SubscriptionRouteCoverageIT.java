package com.odontorisas.subscription;

import com.odontorisas.infra.security.ReadOnlyExemptions;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Candado de la regla de solo lectura (add-subscriptions D5): recorre <b>todas</b> las rutas registradas. Si falla por un
 * endpoint nuevo, casi siempre no hay que tocar nada aquí: una escritura de la clínica debe quedar bloqueada.
 */
@SpringBootTest
@Import(SubscriptionRouteCoverageIT.UndeclaredWrites.class)
class SubscriptionRouteCoverageIT extends AbstractSubscriptionHttpIT {

    private static final String READ_ONLY_TYPE = "/errors/subscription-read-only";

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    private record Route(HttpMethod method, String pattern) {}

    /** Escrituras que nadie declaró, también bajo los prefijos que tienen excepciones. */
    @TestConfiguration
    static class UndeclaredWrites {
        @RestController
        static class UndeclaredController {
            @PostMapping({"/nuevo", "/auth/nuevo", "/me/nuevo"})
            String write() {
                return "escrito";
            }
        }
    }

    private List<Route> routes() {
        List<Route> routes = new ArrayList<>();
        mappings.getHandlerMethods().forEach((info, handler) -> {
            if (handler.getBeanType().getName().startsWith("com.odontorisas")) {
                info.getMethodsCondition().getMethods().forEach(method -> info.getPatternValues()
                    .forEach(pattern -> routes.add(new Route(method.asHttpMethod(), pattern))));
            }
        });
        return routes;
    }

    private MockHttpServletResponse callAs(String token, Route route) throws Exception {
        String path = route.pattern().replaceAll("\\{[^}]+}", "1");
        return call(route.method(), path, token, ReadOnlyExemptions.isRead(route.method()) ? null : "{}")
            .andReturn().getResponse();
    }

    @Test
    void every_write_is_blocked_or_explicitly_exempt() throws Exception {
        Clinic blocked = clinic(-8);
        List<Route> writes = routes().stream().filter(r -> !ReadOnlyExemptions.isRead(r.method())).toList();
        assertThat(writes).as("si el recorrido estuviera vacío, pasaría sin comprobar nada").hasSizeGreaterThan(50)
            .contains(new Route(HttpMethod.POST, "/auth/nuevo"), new Route(HttpMethod.POST, "/me/nuevo"));

        TreeSet<String> notBlocked = new TreeSet<>();
        for (Route route : writes) {
            if (route.pattern().startsWith("/platform/")) {
                continue; // Un token de clínica no pasa del rol: lo prueba SubscriptionControllerIT.
            }
            if (!callAs(blocked.admin(), route).getContentAsString().contains(READ_ONLY_TYPE)) {
                notBlocked.add(route.method() + " " + route.pattern());
            }
        }

        TreeSet<String> exempt = new TreeSet<>();
        ReadOnlyExemptions.ROUTES.forEach((path, methods) -> methods.forEach(m -> exempt.add(m + " " + path)));
        assertThat(notBlocked).as("solo pasan las exceptuadas, y toda excepción corresponde a una ruta real").isEqualTo(exempt);
        assertThat(ReadOnlyExemptions.ROUTES.keySet()).noneMatch(path -> path.contains("*") || path.contains("{"));
    }

    @Test
    void no_read_is_blocked() throws Exception {
        Clinic blocked = clinic(-8);
        List<Route> reads = routes().stream().filter(r -> r.method() == HttpMethod.GET).toList();
        assertThat(reads).hasSizeGreaterThan(20);
        for (Route route : reads) {
            assertThat(callAs(blocked.admin(), route).getContentAsString()).as(route.toString()).doesNotContain(READ_ONLY_TYPE);
        }
    }

    /** El interceptor deja pasar los GET, así que ninguno puede escribir: su servicio debe ser de solo lectura. */
    @Test
    void every_get_only_calls_read_only_services() {
        JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.odontorisas");
        List<String> writing = new ArrayList<>();
        int checked = 0;
        for (JavaClass controller : classes) {
            if (!controller.isAnnotatedWith(RestController.class)) {
                continue;
            }
            for (JavaMethod method : controller.getMethods()) {
                if (!method.isAnnotatedWith(GetMapping.class)) {
                    continue;
                }
                for (JavaMethodCall call : method.getMethodCallsFromSelf()) {
                    JavaClass owner = call.getTargetOwner();
                    if (!owner.isAnnotatedWith(Service.class)) {
                        continue;
                    }
                    checked++;
                    JavaMethod target = call.getTarget().resolveMember().orElseThrow();
                    Transactional tx = target.isAnnotatedWith(Transactional.class)
                        ? target.getAnnotationOfType(Transactional.class)
                        : owner.tryGetAnnotationOfType(Transactional.class).orElse(null);
                    if (tx != null && !tx.readOnly()) {
                        writing.add(method.getFullName() + " -> " + target.getName());
                    }
                }
            }
        }
        assertThat(checked).isGreaterThan(20);
        assertThat(writing).isEmpty();
    }
}
