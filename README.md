# codealpha_task4

# Hotel Reservation System


A professional, self-contained Java console application for hotel room reservations.
This project demonstrates OOP design, DAO persistence, and a service layer with both file-based storage and optional SQLite backend.

 # Features
 
 Search Rooms by type and date range
 
 Room Categories: STANDARD, DELUXE, SUITE
 
 Book Reservations with check-in and check-out dates
 
 Cancel Reservations (auto-refunds supported)
 
 Payment Simulation (CARD, CASH, WALLET) with basic authorization/decline logic


 Booking Details View including payment history
 
 Persistence Options:
 
 Default: File-based JSON/CSV-like storage (no dependencies)
 
 Optional: SQLite database (plug-and-play with JDBC driver)

# Tech Stack

Java SE (17+) – no external dependencies required

Persistence:
Default: Custom file I/O (FilePersistence)

Optional: SQLite (SQLitePersistence, requires JDBC driver)

# Architecture:

Domain-driven models (Room, Reservation, Payment)

Service layer (BookingService)

Console UI (ConsoleUI)

# Getting Started

1. Clone & Compile
   
git clone https://github.com/your-username/hotel-reservation-system.git
cd hotel-reservation-system
javac HotelApp.java

2. Run
java HotelApp

3. Usage

You’ll see an interactive menu:

 HOTEL RESERVATION SYSTEM 
1) Search rooms
2) Make a reservation
3) Cancel a reservation
4) View booking details
0) Exit
Choose:

# Persistence Options 

Default (File Persistence)

Data is stored locally under a hotel_data/ folder:

rooms.json

reservations.json

payments.json

SQLite (Optional)

Download the SQLite JDBC Driver

Place it on the classpath

Flip the flag in HotelApp.java:

private static final boolean USE_SQLITE = true;


Recompile & run

# Project Structure
 
 HotelApp.java

 Domain Models (Room, Reservation, Payment)

Persistence Layer (FilePersistence, SQLitePersistence)

 Service Layer (BookingService)
 
 Console UI (ConsoleUI)


# Example Run

 HOTEL RESERVATION SYSTEM 
1) Search rooms
2) Make a reservation
3) Cancel a reservation
4) View booking details
0) Exit
Choose: 1
Room type? 1=STANDARD, 2=DELUXE, 3=SUITE, 0=ANY
Check-in (yyyy-MM-dd): 2025-09-01
Check-out (yyyy-MM-dd): 2025-09-03

Available rooms:
  #101 Room 101 (STANDARD) - $59.00/night
  #102 Room 102 (STANDARD) - $59.00/night

  
  # Roadmap

 Add user authentication / multi-user support

 Extend SQLite persistence (full CRUD)

 Export booking confirmations to PDF

 Add basic reporting (occupancy rates, revenue)
