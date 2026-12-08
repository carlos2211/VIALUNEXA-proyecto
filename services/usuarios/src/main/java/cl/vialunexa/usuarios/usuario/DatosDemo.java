package cl.vialunexa.usuarios.usuario;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crea la cuenta de administrador y, si DEMO_DATA=true, las cuentas de prueba del prototipo.
 * La contraseña del administrador se toma de ADMIN_PASSWORD.
 */
@Component
public class DatosDemo implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatosDemo.class);

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwords;
    private final boolean demo;
    private final String adminEmail;
    private final String adminPassword;

    public DatosDemo(UsuarioRepository usuarios, PasswordEncoder passwords,
        @Value("${app.demo-data}") boolean demo,
        @Value("${app.admin.email}") String adminEmail,
        @Value("${app.admin.password}") String adminPassword) {
        this.usuarios = usuarios;
        this.passwords = passwords;
        this.demo = demo;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        crear("admin", "Administración Vialunexa", adminEmail, "+56 9 1111 1111", adminPassword);
        if ("admin123".equals(adminPassword)) {
            log.warn("El administrador usa la contraseña de demostración. Configura ADMIN_PASSWORD en producción.");
        }
        if (demo) {
            crear("conductor", "Pedro Soto", "conductor@vialunexa.cl", "+56 9 2222 2222", "conductor123");
            crear("cliente", "María González", "cliente@vialunexa.cl", "+56 9 3333 3333", "cliente123");
        }
    }

    private void crear(String rol, String nombre, String email, String telefono, String password) {
        String e = UsuarioService.normalizarEmail(email);
        if (!usuarios.existsByEmail(e)) {
            usuarios.save(new Usuario(rol, nombre, e, telefono, passwords.encode(password)));
        }
    }
}
