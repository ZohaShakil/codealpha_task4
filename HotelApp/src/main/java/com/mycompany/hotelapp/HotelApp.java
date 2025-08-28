/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 */

package com.mycompany.hotelapp;

/**
 *
 * @author zohas
 */



import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

public class HotelApp {
    // ======= CONFIG =======
    private static final boolean USE_SQLITE = false; // flip to true if you include SQLite JDBC

    public static void main(String[] args) {
        Persistence persistence;
        if (USE_SQLITE) {
            persistence = new SQLitePersistence("hotel.db");
        } else {
            persistence = new FilePersistence("hotel_data");
        }
        BookingService service = new BookingService(persistence);
        new ConsoleUI(service).run();
    }
}

// ========================= DOMAIN =========================
enum RoomType { STANDARD, DELUXE, SUITE }

enum ReservationStatus { CONFIRMED, CANCELLED }

enum PaymentStatus { AUTHORIZED, DECLINED, REFUNDED }

enum PaymentMethod { CARD, CASH, WALLET }

class Room implements Serializable {
    public final long id;
    public final String number; // e.g. "101"
    public final RoomType type;
    public final double pricePerNight;

    Room(long id, String number, RoomType type, double pricePerNight) {
        this.id = id; this.number = number; this.type = type; this.pricePerNight = pricePerNight;
    }

    @Override public String toString() {
        return String.format("#%d Room %s (%s) - $%.2f/night", id, number, type, pricePerNight);
    }
}

class Reservation implements Serializable {
    public final long id;
    public final long roomId;
    public final String guestName;
    public final LocalDate checkIn;
    public final LocalDate checkOut; // exclusive
    public final double totalAmount;
    public final ReservationStatus status;
    public final LocalDateTime createdAt;

    Reservation(long id, long roomId, String guestName, LocalDate checkIn, LocalDate checkOut,
                double totalAmount, ReservationStatus status, LocalDateTime createdAt) {
        this.id = id; this.roomId = roomId; this.guestName = guestName; this.checkIn = checkIn;
        this.checkOut = checkOut; this.totalAmount = totalAmount; this.status = status; this.createdAt = createdAt;
    }

    @Override public String toString() {
        return String.format("Reservation #%d | RoomId=%d | %s | %s to %s | Total=$%.2f | %s",
                id, roomId, guestName, checkIn, checkOut, totalAmount, status);
    }
}

class Payment implements Serializable {
    public final long id;
    public final long reservationId;
    public final double amount;
    public final PaymentMethod method;
    public final PaymentStatus status;
    public final String transactionRef;
    public final LocalDateTime paidAt;

    Payment(long id, long reservationId, double amount, PaymentMethod method,
            PaymentStatus status, String transactionRef, LocalDateTime paidAt) {
        this.id = id; this.reservationId = reservationId; this.amount = amount; this.method = method;
        this.status = status; this.transactionRef = transactionRef; this.paidAt = paidAt;
    }

    @Override public String toString() {
        return String.format("Payment #%d | Res=%d | $%.2f | %s | %s | Ref=%s", id, reservationId, amount, method, status, transactionRef);
    }
}

// ========================= PERSISTENCE PORT =========================
interface Persistence {
    void init();
    List<Room> getRooms();
    Room getRoomById(long id);
    void upsertRooms(List<Room> rooms);

    List<Reservation> getReservations();
    Reservation getReservationById(long id);
    void saveReservation(Reservation r);
    void updateReservation(Reservation r);

    List<Payment> getPayments();
    void savePayment(Payment p);
}

// ========================= FILE-BASED IMPLEMENTATION =========================
class FilePersistence implements Persistence {
    private final Path dir;
    private final Path roomsFile;
    private final Path reservationsFile;
    private final Path paymentsFile;

    private final AtomicLong roomSeq = new AtomicLong(100);
    private final AtomicLong reservationSeq = new AtomicLong(1000);
    private final AtomicLong paymentSeq = new AtomicLong(5000);

    private List<Room> rooms = new ArrayList<>();
    private List<Reservation> reservations = new ArrayList<>();
    private List<Payment> payments = new ArrayList<>();

    FilePersistence(String folder) {
        this.dir = Paths.get(folder);
        this.roomsFile = dir.resolve("rooms.json");
        this.reservationsFile = dir.resolve("reservations.json");
        this.paymentsFile = dir.resolve("payments.json");
    }

    @Override public void init() {
        try { Files.createDirectories(dir); } catch (IOException ignored) {}
        // Load if exists
        rooms = readRooms();
        reservations = readReservations();
        payments = readPayments();
        if (rooms.isEmpty()) seedRooms();
        // Rebuild sequences
        rooms.stream().map(r -> r.id).max(Long::compare).ifPresent(roomSeq::set);
        reservations.stream().map(r -> r.id).max(Long::compare).ifPresent(reservationSeq::set);
        payments.stream().map(p -> p.id).max(Long::compare).ifPresent(paymentSeq::set);
    }

    private void seedRooms() {
        List<Room> defaults = List.of(
            new Room(roomSeq.incrementAndGet(), "101", RoomType.STANDARD, 59.0),
            new Room(roomSeq.incrementAndGet(), "102", RoomType.STANDARD, 59.0),
            new Room(roomSeq.incrementAndGet(), "201", RoomType.DELUXE,   89.0),
            new Room(roomSeq.incrementAndGet(), "202", RoomType.DELUXE,   89.0),
            new Room(roomSeq.incrementAndGet(), "301", RoomType.SUITE,   149.0)
        );
        upsertRooms(defaults);
    }

    @Override public List<Room> getRooms() { return new ArrayList<>(rooms); }

    @Override public Room getRoomById(long id) {
        return rooms.stream().filter(r -> r.id == id).findFirst().orElse(null);
    }

    @Override public void upsertRooms(List<Room> newRooms) {
        this.rooms = new ArrayList<>(newRooms);
        writeRooms();
    }

    @Override public List<Reservation> getReservations() { return new ArrayList<>(reservations); }

    @Override public Reservation getReservationById(long id) {
        return reservations.stream().filter(r -> r.id == id).findFirst().orElse(null);
    }

    @Override public void saveReservation(Reservation r) {
        Reservation withId = r.id == 0 ? new Reservation(
            reservationSeq.incrementAndGet(), r.roomId, r.guestName, r.checkIn, r.checkOut,
            r.totalAmount, r.status, r.createdAt) : r;
        reservations.add(withId);
        writeReservations();
    }

    @Override public void updateReservation(Reservation r) {
        reservations.removeIf(x -> x.id == r.id);
        reservations.add(r);
        writeReservations();
    }

    @Override public List<Payment> getPayments() { return new ArrayList<>(payments); }

    @Override public void savePayment(Payment p) {
        Payment withId = p.id == 0 ? new Payment(
            paymentSeq.incrementAndGet(), p.reservationId, p.amount, p.method,
            p.status, p.transactionRef, p.paidAt) : p;
        payments.add(withId);
        writePayments();
    }

    // ---------- Simple JSON-ish persistence ----------
    private void writeRooms() { writeObject(roomsFile, serializeRooms(rooms)); }
    private void writeReservations() { writeObject(reservationsFile, serializeReservations(reservations)); }
    private void writePayments() { writeObject(paymentsFile, serializePayments(payments)); }

    private List<Room> readRooms() { return parseRooms(readObject(roomsFile)); }
    private List<Reservation> readReservations() { return parseReservations(readObject(reservationsFile)); }
    private List<Payment> readPayments() { return parsePayments(readObject(paymentsFile)); }

    private static void writeObject(Path path, String content) {
        try { Files.writeString(path, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING); }
        catch (IOException e) { throw new RuntimeException(e); }
    }

    private static String readObject(Path path) {
        if (!Files.exists(path)) return "";
        try { return Files.readString(path); } catch (IOException e) { return ""; }
    }

    // Minimal, safe-ish CSV style for portability
    private static String esc(String s){ return s.replace("\\", "\\\\").replace("\n","\\n").replace(",","\\,"); }
    private static String unesc(String s){ return s.replace("\\,", ",").replace("\\n","\n").replace("\\\\","\\"); }

    private static String serializeRooms(List<Room> list) {
        StringBuilder sb = new StringBuilder("id,number,type,price\n");
        for (Room r : list) sb.append(r.id).append(',').append(esc(r.number)).append(',').append(r.type).append(',').append(r.pricePerNight).append('\n');
        return sb.toString();
    }
    private static List<Room> parseRooms(String s) {
        List<Room> out = new ArrayList<>(); if (s.isBlank()) return out; String[] lines = s.split("\n");
        for (int i=1;i<lines.length;i++){ if(lines[i].isBlank()) continue; String[] c = splitCSV(lines[i]);
            out.add(new Room(Long.parseLong(c[0]), unesc(c[1]), RoomType.valueOf(c[2]), Double.parseDouble(c[3])));
        } return out;
    }

    private static String serializeReservations(List<Reservation> list) {
        StringBuilder sb = new StringBuilder("id,roomId,guest,checkIn,checkOut,total,status,createdAt\n");
        for (Reservation r : list) sb.append(r.id).append(',').append(r.roomId).append(',').append(esc(r.guestName))
            .append(',').append(r.checkIn).append(',').append(r.checkOut).append(',').append(r.totalAmount)
            .append(',').append(r.status).append(',').append(r.createdAt).append('\n');
        return sb.toString();
    }
    private static List<Reservation> parseReservations(String s) {
        List<Reservation> out = new ArrayList<>(); if (s.isBlank()) return out; String[] lines = s.split("\n");
        for (int i=1;i<lines.length;i++){ if(lines[i].isBlank()) continue; String[] c = splitCSV(lines[i]);
            out.add(new Reservation(Long.parseLong(c[0]), Long.parseLong(c[1]), unesc(c[2]),
                    LocalDate.parse(c[3]), LocalDate.parse(c[4]), Double.parseDouble(c[5]),
                    ReservationStatus.valueOf(c[6]), LocalDateTime.parse(c[7])));
        } return out;
    }

    private static String serializePayments(List<Payment> list) {
        StringBuilder sb = new StringBuilder("id,resId,amount,method,status,ref,paidAt\n");
        for (Payment p : list) sb.append(p.id).append(',').append(p.reservationId).append(',').append(p.amount)
            .append(',').append(p.method).append(',').append(p.status).append(',').append(esc(p.transactionRef))
            .append(',').append(p.paidAt).append('\n');
        return sb.toString();
    }
    private static List<Payment> parsePayments(String s) {
        List<Payment> out = new ArrayList<>(); if (s.isBlank()) return out; String[] lines = s.split("\n");
        for (int i=1;i<lines.length;i++){ if(lines[i].isBlank()) continue; String[] c = splitCSV(lines[i]);
            out.add(new Payment(Long.parseLong(c[0]), Long.parseLong(c[1]), Double.parseDouble(c[2]),
                    PaymentMethod.valueOf(c[3]), PaymentStatus.valueOf(c[4]), unesc(c[5]), LocalDateTime.parse(c[6])));
        } return out;
    }

    private static String[] splitCSV(String line){
        List<String> cols = new ArrayList<>(); StringBuilder cur = new StringBuilder(); boolean esc = false;
        for(char ch: line.toCharArray()){
            if(esc){ cur.append(ch); esc=false; }
            else if(ch=='\\'){ esc=true; }
            else if(ch==','){ cols.add(cur.toString()); cur.setLength(0); }
            else cur.append(ch);
        } cols.add(cur.toString());
        return cols.toArray(new String[0]);
    }
}

// ========================= (Optional) SQLite IMPLEMENTATION (stub to show structure) =========================
class SQLitePersistence implements Persistence {
    private final String dbPath;
    SQLitePersistence(String dbFile){ this.dbPath = dbFile; }
    @Override public void init() { System.out.println("[SQLite mode requested] Add JDBC driver and implement if needed."); }
    @Override public List<Room> getRooms() { return List.of(); }
    @Override public Room getRoomById(long id) { return null; }
    @Override public void upsertRooms(List<Room> rooms) { }
    @Override public List<Reservation> getReservations() { return List.of(); }
    @Override public Reservation getReservationById(long id) { return null; }
    @Override public void saveReservation(Reservation r) { }
    @Override public void updateReservation(Reservation r) { }
    @Override public List<Payment> getPayments() { return List.of(); }
    @Override public void savePayment(Payment p) { }
}

// ========================= SERVICE LAYER =========================
class BookingService {
    private final Persistence db;
    private final DateTimeFormatter DF = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    BookingService(Persistence db) {
        this.db = db; this.db.init();
    }

    public List<Room> searchAvailable(RoomType type, LocalDate in, LocalDate out) {
        List<Room> rooms = db.getRooms();
        List<Reservation> reservations = db.getReservations();
        List<Room> filtered = new ArrayList<>();
        for (Room r : rooms) {
            if (type != null && r.type != type) continue;
            boolean free = true;
            for (Reservation res : reservations) {
                if (res.roomId == r.id && res.status == ReservationStatus.CONFIRMED) {
                    if (datesOverlap(in, out, res.checkIn, res.checkOut)) { free = false; break; }
                }
            }
            if (free) filtered.add(r);
        }
        filtered.sort(Comparator.comparingDouble(rr -> rr.pricePerNight));
        return filtered;
    }

    private boolean datesOverlap(LocalDate aStart, LocalDate aEnd, LocalDate bStart, LocalDate bEnd) {
        return !aEnd.isEqual(bStart) && !aStart.isEqual(bEnd) && (aStart.isBefore(bEnd) && bStart.isBefore(aEnd));
    }

    public Reservation book(long roomId, String guest, LocalDate in, LocalDate out, PaymentMethod method) {
        Room room = db.getRoomById(roomId);
        if (room == null) throw new IllegalArgumentException("Room not found");
        if (!searchAvailable(room.type, in, out).stream().anyMatch(r -> r.id == roomId))
            throw new IllegalStateException("Room not available for the given dates");

        long nights = Duration.between(in.atStartOfDay(), out.atStartOfDay()).toDays();
        if (nights <= 0) throw new IllegalArgumentException("Check-out must be after check-in");
        double total = nights * room.pricePerNight;
        Reservation r = new Reservation(0, roomId, guest, in, out, total, ReservationStatus.CONFIRMED, LocalDateTime.now());
        db.saveReservation(r);

        // simulate payment
        PaymentStatus st = simulateAuthorization(total) ? PaymentStatus.AUTHORIZED : PaymentStatus.DECLINED;
        String ref = (st == PaymentStatus.AUTHORIZED ? "AUTH" : "DECL") + "-" + UUID.randomUUID().toString().substring(0,8).toUpperCase();
        Payment p = new Payment(0, r.id, total, method, st, ref, LocalDateTime.now());
        db.savePayment(p);
        if (st == PaymentStatus.DECLINED) {
            // auto-cancel
            Reservation cancelled = new Reservation(r.id, r.roomId, r.guestName, r.checkIn, r.checkOut, r.totalAmount, ReservationStatus.CANCELLED, r.createdAt);
            db.updateReservation(cancelled);
            throw new IllegalStateException("Payment declined. Reservation auto-cancelled. Ref=" + ref);
        }
        return r;
    }

    public Reservation cancel(long reservationId) {
        Reservation r = db.getReservationById(reservationId);
        if (r == null) throw new IllegalArgumentException("Reservation not found");
        if (r.status == ReservationStatus.CANCELLED) return r;
        Reservation cancelled = new Reservation(r.id, r.roomId, r.guestName, r.checkIn, r.checkOut, r.totalAmount, ReservationStatus.CANCELLED, r.createdAt);
        db.updateReservation(cancelled);
        // record refund
        Payment refund = new Payment(0, r.id, -r.totalAmount, PaymentMethod.CARD, PaymentStatus.REFUNDED,
                "REF-"+UUID.randomUUID().toString().substring(0,8).toUpperCase(), LocalDateTime.now());
        db.savePayment(refund);
        return cancelled;
    }

    public String reservationDetails(long id) {
        Reservation r = db.getReservationById(id);
        if (r == null) return "No reservation with id " + id;
        Room room = db.getRoomById(r.roomId);
        StringBuilder sb = new StringBuilder();
        sb.append("\n==== BOOKING DETAILS ====\n");
        sb.append("Reservation ID : ").append(r.id).append('\n');
        sb.append("Guest          : ").append(r.guestName).append('\n');
        sb.append("Room           : ").append(room != null ? room.number+" ("+room.type+")" : r.roomId).append('\n');
        sb.append("Dates          : ").append(r.checkIn).append(" -> ").append(r.checkOut).append('\n');
        sb.append("Nights         : ").append(Duration.between(r.checkIn.atStartOfDay(), r.checkOut.atStartOfDay()).toDays()).append('\n');
        sb.append(String.format("Total          : $%.2f\n", r.totalAmount));
        sb.append("Status         : ").append(r.status).append('\n');
        // attach payments
        sb.append("Payments: \n");
        for (Payment p : db.getPayments()) if (p.reservationId == r.id)
            sb.append("  - ").append(p).append('\n');
        return sb.toString();
    }

    private boolean simulateAuthorization(double amount) {
        // Simple risk logic: higher amounts have slightly higher decline chance
        double declineProb = Math.min(0.20, amount / 2000.0); // up to 20%
        return Math.random() > declineProb;
    }
}

// ========================= CONSOLE UI =========================
class ConsoleUI {
    private final BookingService service;
    private final Scanner in = new Scanner(System.in);

    ConsoleUI(BookingService service){ this.service = service; }

    public void run(){
        while(true){
            try {
                printMenu();
                String choice = in.nextLine().trim();
                switch (choice) {
                    case "1" -> handleSearch();
                    case "2" -> handleBook();
                    case "3" -> handleCancel();
                    case "4" -> handleView();
                    case "0" -> { System.out.println("Goodbye!"); return; }
                    default -> System.out.println("Unknown option\n");
                }
            } catch (Exception ex) {
                System.out.println("[Error] " + ex.getMessage());
            }
        }
    }

    private void printMenu(){
        System.out.println("\n===== HOTEL RESERVATION SYSTEM =====");
        System.out.println("1) Search rooms");
        System.out.println("2) Make a reservation");
        System.out.println("3) Cancel a reservation");
        System.out.println("4) View booking details");
        System.out.println("0) Exit");
        System.out.print("Choose: ");
    }

    private void handleSearch(){
        RoomType type = askType();
        LocalDate inDate = askDate("Check-in (yyyy-MM-dd)");
        LocalDate outDate = askDate("Check-out (yyyy-MM-dd)");
        List<Room> avail = service.searchAvailable(type, inDate, outDate);
        if (avail.isEmpty()) System.out.println("No rooms available for your criteria.");
        else {
            System.out.println("Available rooms:");
            for (Room r : avail) System.out.println("  " + r);
        }
    }

    private void handleBook(){
        RoomType type = askType();
        LocalDate inDate = askDate("Check-in (yyyy-MM-dd)");
        LocalDate outDate = askDate("Check-out (yyyy-MM-dd)");
        List<Room> avail = service.searchAvailable(type, inDate, outDate);
        if (avail.isEmpty()) { System.out.println("No rooms available."); return; }
        System.out.println("Pick a room by ID from the list:");
        for (Room r : avail) System.out.println("  " + r);
        System.out.print("Room ID: ");
        long rid = Long.parseLong(in.nextLine().trim());
        System.out.print("Guest full name: ");
        String guest = in.nextLine().trim();
        PaymentMethod method = askPaymentMethod();
        Reservation r = service.book(rid, guest, inDate, outDate, method);
        System.out.println("\nBooked successfully! ID=" + r.id);
        System.out.println(service.reservationDetails(r.id));
    }

    private void handleCancel(){
        System.out.print("Reservation ID to cancel: ");
        long id = Long.parseLong(in.nextLine().trim());
        Reservation r = service.cancel(id);
        System.out.println("Cancelled: " + r);
    }

    private void handleView(){
        System.out.print("Reservation ID to view: ");
        long id = Long.parseLong(in.nextLine().trim());
        System.out.println(service.reservationDetails(id));
    }

    private RoomType askType(){
        System.out.println("Room type? 1=STANDARD, 2=DELUXE, 3=SUITE, 0=ANY");
        String c = in.nextLine().trim();
        return switch (c) {
            case "1" -> RoomType.STANDARD;
            case "2" -> RoomType.DELUXE;
            case "3" -> RoomType.SUITE;
            default -> null;
        };
    }

    private PaymentMethod askPaymentMethod(){
        System.out.println("Payment method? 1=CARD  2=CASH  3=WALLET");
        String c = in.nextLine().trim();
        return switch (c) {
            case "2" -> PaymentMethod.CASH;
            case "3" -> PaymentMethod.WALLET;
            default -> PaymentMethod.CARD;
        };
    }

    private LocalDate askDate(String prompt){
        while(true){
            try {
                System.out.print(prompt + ": ");
                String s = in.nextLine().trim();
                return LocalDate.parse(s);
            } catch (Exception e) {
                System.out.println("Bad date. Use yyyy-MM-dd.");
            }
        }
    }
}
