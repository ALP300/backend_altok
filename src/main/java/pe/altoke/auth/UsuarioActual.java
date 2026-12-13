package pe.altoke.auth;

public record UsuarioActual(long id, String username, String rol) {
    public boolean esJefe() {
        return rol.equals("ADMIN") || rol.equals("SUPERVISOR");
    }
}
