# Movie Seat Reservation System
React, Spring Boot, MySQL 8. Needs JDK 17+, Maven, Node 18+.

## Run
1. Database (this drops and recreates `cinema`): `mysql -u root -p < database/schema.sql`
2. Backend (port 8080): set `DB_USER` / `DB_PASSWORD` (default root/root), then `cd backend && mvn spring-boot:run`
3. Frontend: `cd frontend && npm install && npm run dev`, then open http://localhost:5173
4. Postman: import `postman/collection.json` and run the requests in order on a fresh database.

## API
| Method | Path | Purpose |
|---|---|---|
| GET | /api/movies | Movies |
| GET | /api/movies/{id}/seats?available=true | Available seats (omit the query for all) |
| POST | /api/bookings | Reserve |
| GET | /api/bookings/{id} | Booking details |
| PATCH | /api/bookings/{id}/cancel | Cancel |
| GET | /api/users/{email}/bookings | User history |

## Design (for the viva)
- users 1-N bookings, movies 1-N seats and bookings, bookings N-M seats (booking_seats).
- `seats.booking_id` is the live reservation; `booking_seats` preserves history.
- **Concurrency:** `UPDATE ... WHERE booking_id IS NULL` locks the seat rows. The second request updates fewer rows than asked, gets 409 and is rolled back.
- **Duplicates:** `bookings.request_key` is UNIQUE; a repeat returns the original booking.
- **Cancellation:** status change and seat release happen in one transaction; a repeat gets 409.
- Price and discount are calculated on the server.
- Limitation: there is no login, so anyone who knows an email or booking ID can view or cancel.

## Concurrency test
Run in bash on a fresh database; expect one 201 and one 409.

    for k in x y; do curl -s -w " %{http_code}\n" -H "Content-Type: application/json" -d "{\"movieId\":2,\"name\":\"$k\",\"email\":\"$k@test.com\",\"seats\":[\"A1\"],\"requestKey\":\"$k\"}" http://localhost:8080/api/bookings & done; wait

## Screenshots
Add to `screenshots/`: movie list, seat layout, confirmation, history, Postman results.
