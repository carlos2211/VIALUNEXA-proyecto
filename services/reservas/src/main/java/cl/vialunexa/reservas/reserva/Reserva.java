package cl.vialunexa.reservas.reserva;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "reserva")
public class Reserva {

    public static final String PENDIENTE = "Pendiente";
    public static final String CONFIRMADA = "Confirmada";
    public static final String EN_CURSO = "En curso";
    public static final String FINALIZADA = "Finalizada";
    public static final String CANCELADA = "Cancelada";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String codigo;

    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(name = "tipo_servicio_id")
    private Long tipoServicioId;

    @Column(name = "tarifa_id")
    private Long tarifaId;

    private String modalidad;
    private LocalDateTime inicio;

    @Column(name = "fin_estimado")
    private LocalDateTime finEstimado;

    private String origen;
    private String destino;
    private String trayecto;
    private int km;

    @Column(name = "minutos_espera")
    private int minutosEspera;

    private int pasajeros;

    @Column(name = "contacto_nombre")
    private String contactoNombre;

    @Column(name = "contacto_telefono")
    private String contactoTelefono;

    @Column(name = "contacto_email")
    private String contactoEmail;

    private String notas;

    /** CLP, congelado al reservar */
    private int precio;

    private String estado = PENDIENTE;

    @CreationTimestamp
    @Column(name = "creado_en", updatable = false)
    private LocalDateTime creadoEn;

    protected Reserva() {
    }

    public Reserva(String codigo, Long clienteId, Long tipoServicioId, Long tarifaId, String modalidad,
        LocalDateTime inicio, LocalDateTime finEstimado, String origen, String destino, String trayecto, int km,
        int minutosEspera, int pasajeros, String contactoNombre, String contactoTelefono, String contactoEmail,
        String notas, int precio) {
        this.codigo = codigo;
        this.clienteId = clienteId;
        this.tipoServicioId = tipoServicioId;
        this.tarifaId = tarifaId;
        this.modalidad = modalidad;
        this.inicio = inicio;
        this.finEstimado = finEstimado;
        this.origen = origen;
        this.destino = destino;
        this.trayecto = trayecto;
        this.km = km;
        this.minutosEspera = minutosEspera;
        this.pasajeros = pasajeros;
        this.contactoNombre = contactoNombre;
        this.contactoTelefono = contactoTelefono;
        this.contactoEmail = contactoEmail;
        this.notas = notas;
        this.precio = precio;
    }

    public boolean cerrada() {
        return FINALIZADA.equals(estado) || CANCELADA.equals(estado);
    }

    void cambiarEstado(String nuevo) {
        this.estado = nuevo;
    }

    public Long getId() { return id; }
    public String getCodigo() { return codigo; }
    public Long getClienteId() { return clienteId; }
    public Long getTipoServicioId() { return tipoServicioId; }
    public Long getTarifaId() { return tarifaId; }
    public String getModalidad() { return modalidad; }
    public LocalDateTime getInicio() { return inicio; }
    public LocalDateTime getFinEstimado() { return finEstimado; }
    public String getOrigen() { return origen; }
    public String getDestino() { return destino; }
    public String getTrayecto() { return trayecto; }
    public int getKm() { return km; }
    public int getMinutosEspera() { return minutosEspera; }
    public int getPasajeros() { return pasajeros; }
    public String getContactoNombre() { return contactoNombre; }
    public String getContactoTelefono() { return contactoTelefono; }
    public String getContactoEmail() { return contactoEmail; }
    public String getNotas() { return notas; }
    public int getPrecio() { return precio; }
    public String getEstado() { return estado; }
    public LocalDateTime getCreadoEn() { return creadoEn; }
}
