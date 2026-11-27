package com.examnest;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api")
public class ApiController {
    private static final Set<String> CONDITIONS = Set.of("Like New", "Good", "Fair");
    private static final Set<String> ORDER_STATUSES = Set.of("Placed", "Confirmed", "Ready for pickup", "Completed", "Cancelled", "Disputed");
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;

    public ApiController(JdbcTemplate db, PasswordEncoder encoder) { this.db = db; this.encoder = encoder; }

    private void requestGuard(String value) {
        if (!"1".equals(value)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid request origin. Refresh the page and try again.");
    }
    private Map<String,Object> pub(Map<String,Object> u) {
        Map<String,Object> m = new LinkedHashMap<>();
        for (String k : List.of("id", "name", "email", "phone", "address", "role", "active")) if (u.containsKey(k)) m.put(k, u.get(k));
        m.put("loggedIn", true); m.put("canBuy", "USER".equals(u.get("role"))); m.put("canSell", "USER".equals(u.get("role"))); m.put("isAdmin", "ADMIN".equals(u.get("role")));
        return m;
    }
    private Map<String,Object> meRow(long id) {
        List<Map<String,Object>> rows = db.queryForList("SELECT * FROM users WHERE id=?", id);
        if (rows.isEmpty() || !truth(rows.get(0).get("active"))) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Your account is unavailable. Please contact the administrator.");
        return rows.get(0);
    }
    private Map<String,Object> user(HttpSession session) {
        Object id = session.getAttribute("uid");
        if (!(id instanceof Number)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in first.");
        return meRow(((Number) id).longValue());
    }
    private Map<String,Object> student(HttpSession session) {
        Map<String,Object> current = user(session);
        if (!"USER".equals(current.get("role"))) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Student buyer/seller access required.");
        return current;
    }
    private Map<String,Object> admin(HttpSession session) {
        Map<String,Object> current = user(session);
        if (!"ADMIN".equals(current.get("role"))) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin access required.");
        return current;
    }
    private long idOf(Map<String,Object> user) { return ((Number) user.get("id")).longValue(); }
    private long insertAndGetId(String sql, Object... params) {
        KeyHolder keys = new GeneratedKeyHolder();
        db.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < params.length; i++) statement.setObject(i + 1, params[i]);
            return statement;
        }, keys);
        Number key = keys.getKey();
        if (key == null) throw new IllegalStateException("Database did not return a generated ID.");
        return key.longValue();
    }
    private boolean truth(Object value) { return Boolean.TRUE.equals(value) || (value instanceof Number n && n.intValue() != 0); }
    private String val(Map<String,?> map, String key) {
        Object value = map.get(key);
        if (value == null || String.valueOf(value).isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key + " is required.");
        return String.valueOf(value).trim();
    }
    private String text(Map<String,?> map, String key, String fallback, int max) {
        Object v = map.get(key); String value = v == null ? fallback : String.valueOf(v).trim();
        if (value.length() > max) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key + " must be no more than " + max + " characters.");
        return value;
    }
    private BigDecimal money(Map<String,?> map, String key) {
        try { return new BigDecimal(val(map, key)); }
        catch (NumberFormatException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid " + key + "."); }
    }
    private int year(Map<String,?> map) {
        try { int y = Integer.parseInt(val(map, "year")); if (y < 1900 || y > 2100) throw new NumberFormatException(); return y; }
        catch (NumberFormatException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid edition year."); }
    }
    private Map<String,Object> bookRow(Map<String,Object> r) {
        Map<String,Object> b = new LinkedHashMap<>();
        b.put("id",r.get("id")); b.put("topic",r.get("topic")); b.put("subject",r.get("subject")); b.put("type",r.get("type"));
        b.put("title",r.get("title")); b.put("year",r.get("edition_year")); b.put("condition",r.get("condition_name"));
        b.put("mrp",r.get("mrp")); b.put("price",r.get("price")); b.put("seller",r.get("seller")); b.put("city",r.get("city"));
        b.put("desc",r.get("description")); b.put("sold",r.get("sold")); b.put("listingStatus",r.get("listing_status"));
        Object owner=r.get("owner_id"); b.put("sellerKey",owner==null?"CATALOG:"+String.valueOf(r.get("seller")):"USER:"+String.valueOf(owner));
        return b;
    }
    private void audit(HttpSession session, String action, String type, Object entityId, String details) {
        Object actor = session.getAttribute("uid");
        db.update("INSERT INTO audit_logs(actor_user_id,action,entity_type,entity_id,details) VALUES(?,?,?,?,?)",
                actor instanceof Number ? ((Number)actor).longValue() : null, action, type, entityId == null ? null : String.valueOf(entityId), details == null ? "" : details);
    }
    private Map<String,Object> book(long id) {
        List<Map<String,Object>> rows = db.queryForList("SELECT * FROM books WHERE id=?", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Book not found.");
        return rows.get(0);
    }
    private void requireBookOwner(HttpSession session, long bookId) {
        Map<String,Object> u = student(session); Map<String,Object> b = book(bookId);
        if (!Objects.equals(b.get("owner_id") == null ? null : ((Number)b.get("owner_id")).longValue(), idOf(u)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can manage only your own book listings.");
    }
    private void restockOrder(long orderId) {
        db.update("UPDATE books b JOIN order_items oi ON oi.book_id=b.id SET b.sold=FALSE,b.listing_status='ACTIVE' WHERE oi.order_id=?", orderId);
    }
    private Map<String,Object> orderRow(long orderId, long buyerId) {
        Map<String,Object> o = db.queryForMap("SELECT * FROM orders WHERE id=? AND user_id=?", orderId, buyerId);
        o.put("items", db.queryForList("SELECT book_title,seller,price FROM order_items WHERE order_id=?", orderId));
        return o;
    }

    @GetMapping("/books")
    public List<Map<String,Object>> books(@RequestParam(required=false) String q, @RequestParam(required=false) String topic,
            @RequestParam(required=false) String subject, @RequestParam(required=false) String condition, @RequestParam(required=false) String sort, HttpSession session) {
        StringBuilder sql = new StringBuilder("SELECT * FROM books WHERE sold=FALSE AND listing_status='ACTIVE' AND EXISTS(SELECT 1 FROM users seller_account WHERE seller_account.id=books.owner_id AND seller_account.active=TRUE)"); List<Object> args = new ArrayList<>();
        if (q != null && !q.isBlank()) { sql.append(" AND (title LIKE ? OR topic LIKE ? OR subject LIKE ? OR seller LIKE ?"); String p="%"+q.trim()+"%"; args.add(p);args.add(p);args.add(p);args.add(p);sql.append(")"); }
        if (topic != null && !topic.isBlank()) { sql.append(" AND topic=?"); args.add(topic); }
        if (subject != null && !subject.isBlank()) { sql.append(" AND subject=?"); args.add(subject); }
        if (condition != null && !condition.isBlank()) { if (!CONDITIONS.contains(condition)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid condition."); sql.append(" AND condition_name=?"); args.add(condition); }
        sql.append(" ORDER BY ").append("low".equals(sort)?"price ASC": "high".equals(sort)?"price DESC":"title".equals(sort)?"title ASC":"id DESC");
        Object viewer=session.getAttribute("uid");
        return db.queryForList(sql.toString(), args.toArray()).stream().map(row->{Map<String,Object> out=bookRow(row);Object owner=row.get("owner_id");out.put("isMine",viewer instanceof Number && owner instanceof Number && ((Number)viewer).longValue()==((Number)owner).longValue());return out;}).toList();
    }

    @PostMapping("/auth/signup")
    public Map<String,Object> signup(@RequestHeader(name="X-ExamNest-Request", required=false) String guard,
            @RequestBody Map<String,String> b, HttpSession session,HttpServletRequest request) {
        requestGuard(guard);
        String email = b.getOrDefault("email","").trim().toLowerCase(Locale.ROOT), password = b.getOrDefault("password","");
        String name = val(b,"name"), phone = val(b,"phone");
        if (name.length()>100 || phone.length()>30 || email.length()>160) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Some fields are too long.");
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Enter a valid email address.");
        if (password.length()<8) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password must contain at least 8 characters.");
        if (!db.queryForList("SELECT id FROM users WHERE email=?",email).isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Email already registered.");
        long id = insertAndGetId("INSERT INTO users(name,email,phone,password_hash,role,active) VALUES(?,?,?,?, 'USER', TRUE)", name,email,phone,encoder.encode(password));
        request.changeSessionId();
        session.setAttribute("uid",id);
        session.setAttribute("role","USER");
        return pub(meRow(id));
    }
    @PostMapping("/auth/login")
    public Map<String,Object> login(@RequestHeader(name="X-ExamNest-Request", required=false) String guard,
            @RequestBody Map<String,String> b, HttpSession session,HttpServletRequest request) {
        requestGuard(guard);
        String email=b.getOrDefault("email","").trim().toLowerCase(Locale.ROOT), password=b.getOrDefault("password","");
        List<Map<String,Object>> rows=db.queryForList("SELECT * FROM users WHERE email=?",email);
        if(rows.isEmpty() || !encoder.matches(password,(String)rows.get(0).get("password_hash")) || !truth(rows.get(0).get("active")))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid email or password, or the account is disabled.");
        Map<String,Object> u = rows.get(0);
        request.changeSessionId();
        session.setAttribute("uid", idOf(u));
        session.setAttribute("role", u.get("role"));
        return pub(u);
    }
    @PostMapping("/auth/logout")
    public Map<String,String> logout(@RequestHeader(name="X-ExamNest-Request", required=false) String guard,HttpSession session) { requestGuard(guard); session.invalidate(); return Map.of("message","Logged out"); }
    @GetMapping("/auth/me")
    public Map<String,Object> me(HttpSession session) { Object id=session.getAttribute("uid"); if(!(id instanceof Number))return Map.of("loggedIn",false); return pub(meRow(((Number)id).longValue())); }

    @PostMapping("/books")
    public Map<String,Object> sell(@RequestHeader(name="X-ExamNest-Request", required=false) String guard,@RequestBody Map<String,Object> b,HttpSession session) {
        requestGuard(guard); Map<String,Object> u=student(session); BigDecimal mrp=money(b,"mrp"), price=money(b,"price"); int edition=year(b);
        if(price.signum()<=0||mrp.signum()<=0||price.compareTo(mrp)>0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Selling price must be positive and no more than original price.");
        String condition=text(b,"condition","Good",30); if(!CONDITIONS.contains(condition))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select a valid book condition.");
        String title=val(b,"title"), topic=val(b,"topic"), subject=val(b,"subject"), city=text(b,"city","India",80), description=text(b,"description","Seller listed book",1000);
        if(title.length()>180||topic.length()>80||subject.length()>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Book title, topic or subject is too long.");
        if(city.isBlank())city="India";
        long id=insertAndGetId("INSERT INTO books(topic,subject,type,title,edition_year,condition_name,mrp,price,seller,city,description,owner_id,listing_status) VALUES(?,?, 'Seller listing',?,?,?,?,?,?,?,?,?,'ACTIVE')",
            topic,subject,title,edition,condition,mrp,price,u.get("name"),city,description,idOf(u));
        audit(session,"BOOK_CREATED","BOOK",id,title); return bookRow(book(id));
    }
    @GetMapping("/seller/books")
    public List<Map<String,Object>> sellerBooks(HttpSession session) { Map<String,Object> u=student(session); return db.queryForList("SELECT * FROM books WHERE owner_id=? ORDER BY created_at DESC,id DESC",idOf(u)).stream().map(this::bookRow).toList(); }
    @PutMapping("/seller/books/{id}")
    public Map<String,Object> updateOwnBook(@PathVariable long id,@RequestHeader(name="X-ExamNest-Request", required=false) String guard,@RequestBody Map<String,Object>b,HttpSession session) {
        requestGuard(guard); requireBookOwner(session,id); Map<String,Object> current=book(id);
        if(truth(current.get("sold")))throw new ResponseStatusException(HttpStatus.CONFLICT,"A sold book cannot be edited.");
        BigDecimal mrp=money(b,"mrp"),price=money(b,"price"); int edition=year(b);
        if(price.signum()<=0||mrp.signum()<=0||price.compareTo(mrp)>0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Selling price must be positive and no more than original price.");
        String condition=text(b,"condition","Good",30);if(!CONDITIONS.contains(condition))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid condition.");
        String title=val(b,"title"),topic=val(b,"topic"),subject=val(b,"subject");if(title.length()>180||topic.length()>80||subject.length()>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Book title/topic/subject is too long.");
        db.update("UPDATE books SET title=?,topic=?,subject=?,edition_year=?,condition_name=?,mrp=?,price=?,city=?,description=? WHERE id=? AND owner_id=? AND sold=FALSE",
            title,topic,subject,edition,condition,mrp,price,text(b,"city","India",80),text(b,"description","",1000),id,idOf(user(session)));
        audit(session,"BOOK_UPDATED","BOOK",id,title); return bookRow(book(id));
    }
    @PatchMapping("/seller/books/{id}")
    public Map<String,Object> sellerListingStatus(@PathVariable long id,@RequestHeader(name="X-ExamNest-Request", required=false) String guard,@RequestBody Map<String,String>b,HttpSession session) {
        requestGuard(guard); requireBookOwner(session,id); Map<String,Object> current=book(id); String status=val(b,"status").toUpperCase(Locale.ROOT);
        if(truth(current.get("sold")))throw new ResponseStatusException(HttpStatus.CONFLICT,"A sold book listing cannot be changed until the order is resolved.");
        if(!Set.of("ACTIVE","REMOVED").contains(status))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Listing status must be ACTIVE or REMOVED.");
        db.update("UPDATE books SET listing_status=? WHERE id=? AND owner_id=?",status,id,idOf(user(session)));audit(session,"BOOK_LISTING_"+status,"BOOK",id,"Seller changed listing status");return bookRow(book(id));
    }

    @Transactional
    @PostMapping("/orders")
    public Map<String,Object> order(@RequestHeader(name="X-ExamNest-Request", required=false) String guard,@RequestBody Map<String,Object>b,HttpSession session) {
        requestGuard(guard); Map<String,Object> u=student(session); Object raw=b.get("bookIds");
        if(!(raw instanceof List<?> ids)||ids.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Cart is empty.");
        if(ids.size()>20)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Please order no more than 20 books at once.");
        String pay=b.getOrDefault("pay","Cash directly to seller").toString();
        if(!Set.of("Cash directly to seller","UPI directly to seller").contains(pay))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose cash or UPI directly to the seller.");
        TreeSet<Long> sortedIds=new TreeSet<>();for(Object x:ids){try{if(!sortedIds.add(Long.parseLong(x.toString())))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Duplicate book in cart.");}catch(NumberFormatException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid book in cart.");}}
        if(sortedIds.size()!=ids.size())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Duplicate book in cart.");
        List<Map<String,Object>> items=new ArrayList<>();BigDecimal total=BigDecimal.ZERO;String sellerKey=null;
        for(Long bid:sortedIds){List<Map<String,Object>> rows=db.queryForList("SELECT * FROM books WHERE id=? AND sold=FALSE AND listing_status='ACTIVE' AND EXISTS(SELECT 1 FROM users seller_account WHERE seller_account.id=books.owner_id AND seller_account.active=TRUE) FOR UPDATE",bid);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.CONFLICT,"A book is no longer available.");Map<String,Object> r=rows.get(0);
            Object owner=r.get("owner_id");if(owner!=null&&((Number)owner).longValue()==idOf(u))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"You cannot buy your own listing.");
            String key=owner==null?"CATALOG:"+String.valueOf(r.get("seller")):"USER:"+owner;if(sellerKey==null)sellerKey=key;else if(!sellerKey.equals(key))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Please checkout books from one seller at a time.");
            items.add(r);total=total.add((BigDecimal)r.get("price"));
        }
        String code="EN"+UUID.randomUUID().toString().replace("-","").substring(0,12).toUpperCase(Locale.ROOT);
        long oid=insertAndGetId("INSERT INTO orders(order_code,user_id,customer_name,phone,address,payment_method,paid,payment_status,total,status) VALUES(?,?,?,?,?,?,FALSE,'PENDING',?,'Placed')",
            code,idOf(u),u.get("name"),u.get("phone"),val(b,"address"),pay,total);
        for(Map<String,Object> r:items){int changed=db.update("UPDATE books SET sold=TRUE WHERE id=? AND sold=FALSE AND listing_status='ACTIVE'",r.get("id"));if(changed!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"A book was purchased by someone else. Refresh your cart.");
            db.update("INSERT INTO order_items(order_id,book_id,book_title,seller,seller_id,price) VALUES(?,?,?,?,?,?)",oid,r.get("id"),r.get("title"),r.get("seller"),r.get("owner_id"),r.get("price"));}
        audit(session,"ORDER_PLACED","ORDER",oid,"Payment method: "+pay+"; payment remains pending");return Map.of("id",oid,"order_code",code,"total",total,"status","Placed","payment_method",pay,"payment_status","PENDING");
    }
    @GetMapping("/orders")
    public List<Map<String,Object>> orders(HttpSession session){Map<String,Object>u=student(session);List<Map<String,Object>> out=db.queryForList("SELECT * FROM orders WHERE user_id=? ORDER BY id DESC",idOf(u));for(Map<String,Object>o:out)o.put("items",db.queryForList("SELECT book_title,seller,price FROM order_items WHERE order_id=?",o.get("id")));return out;}
    @PostMapping("/orders/{id}/cancel")
    @Transactional
    public Map<String,Object> cancelOwnOrder(@PathVariable long id,@RequestHeader(name="X-ExamNest-Request", required=false) String guard,HttpSession session){requestGuard(guard);Map<String,Object>u=student(session);Map<String,Object>o;
        try{o=db.queryForMap("SELECT * FROM orders WHERE id=? AND user_id=? FOR UPDATE",id,idOf(u));}catch(Exception ex){throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Order not found.");}
        if(!"Placed".equals(o.get("status"))||truth(o.get("paid")))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only unpaid orders in Placed status can be cancelled by the buyer.");
        db.update("UPDATE orders SET status='Cancelled',payment_status='NOT_DUE' WHERE id=?",id);restockOrder(id);audit(session,"ORDER_CANCELLED_BY_BUYER","ORDER",id,"Buyer cancelled before seller confirmation");return Map.of("id",id,"status","Cancelled");}

    @GetMapping("/seller/orders")
    public List<Map<String,Object>> sellerOrders(HttpSession session){Map<String,Object>u=student(session);long uid=idOf(u);
        List<Map<String,Object>> os=db.queryForList("SELECT DISTINCT o.* FROM orders o JOIN order_items oi ON oi.order_id=o.id WHERE oi.seller_id=? ORDER BY o.created_at DESC,o.id DESC",uid);
        for(Map<String,Object>o:os)o.put("items",db.queryForList("SELECT book_title,seller,price FROM order_items WHERE order_id=? AND seller_id=?",o.get("id"),uid));return os;}
    @PatchMapping("/seller/orders/{id}")
    @Transactional
    public Map<String,Object> sellerOrderStatus(@PathVariable long id,@RequestHeader(name="X-ExamNest-Request", required=false) String guard,@RequestBody Map<String,String>b,HttpSession session){requestGuard(guard);Map<String,Object>u=student(session);long uid=idOf(u);Map<String,Object>o;
        try{o=db.queryForMap("SELECT * FROM orders WHERE id=? AND EXISTS(SELECT 1 FROM order_items oi WHERE oi.order_id=orders.id AND oi.seller_id=?) FOR UPDATE",id,uid);}catch(Exception ex){throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Sale order not found.");}
        String from=String.valueOf(o.get("status")),to=val(b,"status");boolean paid=truth(o.get("paid"));
        boolean allowed=("Placed".equals(from)&&Set.of("Confirmed","Cancelled").contains(to))||("Confirmed".equals(from)&&Set.of("Ready for pickup","Cancelled").contains(to))||("Ready for pickup".equals(from)&&"Completed".equals(to)&&paid);
        if(!allowed||!ORDER_STATUSES.contains(to))throw new ResponseStatusException(HttpStatus.CONFLICT,"That order status change is not allowed. Follow the order workflow.");
        if("Cancelled".equals(to)&&paid)throw new ResponseStatusException(HttpStatus.CONFLICT,"A paid order cannot be cancelled here. Admin must handle the dispute/refund separately.");
        db.update("UPDATE orders SET status=?,payment_status=CASE WHEN ?='Cancelled' AND paid=FALSE THEN 'NOT_DUE' ELSE payment_status END WHERE id=?",to,to,id);if("Cancelled".equals(to))restockOrder(id);audit(session,"SELLER_ORDER_STATUS","ORDER",id,from+" -> "+to);return Map.of("id",id,"status",to);}
    @PostMapping("/seller/orders/{id}/confirm-payment")
    @Transactional
    public Map<String,Object> confirmOfflinePayment(@PathVariable long id,@RequestHeader(name="X-ExamNest-Request", required=false) String guard,HttpSession session){requestGuard(guard);Map<String,Object>u=student(session);long uid=idOf(u);Map<String,Object>o;
        try{o=db.queryForMap("SELECT * FROM orders WHERE id=? AND EXISTS(SELECT 1 FROM order_items oi WHERE oi.order_id=orders.id AND oi.seller_id=?) FOR UPDATE",id,uid);}catch(Exception ex){throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Sale order not found.");}
        if("Cancelled".equals(o.get("status"))||"Completed".equals(o.get("status")))throw new ResponseStatusException(HttpStatus.CONFLICT,"This order is no longer awaiting payment confirmation.");
        if(truth(o.get("paid")))throw new ResponseStatusException(HttpStatus.CONFLICT,"Payment is already marked confirmed.");
        db.update("UPDATE orders SET paid=TRUE,payment_status='CONFIRMED_BY_SELLER' WHERE id=?",id);audit(session,"OFFLINE_PAYMENT_CONFIRMED_BY_SELLER","ORDER",id,"Seller confirmed receipt of payment; ExamNest did not process or independently verify payment");return Map.of("id",id,"payment_status","CONFIRMED_BY_SELLER","message","Receipt recorded based on seller confirmation.");}

    @GetMapping("/transactions")
    public List<Map<String,Object>> transactions(HttpSession session){Map<String,Object> current=student(session);long uid=idOf(current);
        return db.queryForList("SELECT oi.id AS item_id,oi.book_id,oi.book_title,COALESCE(seller_user.name,oi.seller) AS seller_name,oi.seller_id,oi.price AS item_price,o.id AS order_id,o.order_code,o.user_id AS buyer_id,o.customer_name AS buyer_name,o.phone AS buyer_phone,o.payment_method,o.payment_status,o.paid AS payment_recorded,o.total AS order_total,o.status,o.created_at,seller_user.phone AS seller_phone,CASE WHEN o.user_id=? THEN 'Purchase' ELSE 'Sale' END AS transaction_type FROM order_items oi JOIN orders o ON o.id=oi.order_id LEFT JOIN users seller_user ON seller_user.id=oi.seller_id WHERE o.user_id=? OR oi.seller_id=? ORDER BY o.created_at DESC,o.id DESC",uid,uid,uid);}

    @GetMapping("/admin/summary")
    public Map<String,Object> summary(HttpSession session){admin(session);return Map.of(
        "users",db.queryForObject("SELECT COUNT(*) FROM users WHERE role='USER' AND active=TRUE",Integer.class),
        "disabledUsers",db.queryForObject("SELECT COUNT(*) FROM users WHERE role='USER' AND active=FALSE",Integer.class),
        "orders",db.queryForObject("SELECT COUNT(*) FROM orders",Integer.class),
        "confirmedRevenue",db.queryForObject("SELECT COALESCE(SUM(total),0) FROM orders WHERE paid=TRUE AND status<>'Cancelled'",BigDecimal.class),
        "pendingPayments",db.queryForObject("SELECT COUNT(*) FROM orders WHERE paid=FALSE AND status NOT IN ('Cancelled','Completed')",Integer.class),
        "books",db.queryForObject("SELECT COUNT(*) FROM books WHERE sold=FALSE AND listing_status='ACTIVE'",Integer.class),
        "recentOrders",db.queryForList("SELECT id,order_code,customer_name,total,status,payment_method,payment_status,paid,created_at FROM orders ORDER BY id DESC LIMIT 30"));}
    @GetMapping("/admin/orders")
    public List<Map<String,Object>> adminOrders(HttpSession session){admin(session);List<Map<String,Object>> os=db.queryForList("SELECT * FROM orders ORDER BY created_at DESC,id DESC LIMIT 1000");for(Map<String,Object>o:os)o.put("items",db.queryForList("SELECT book_title,seller,price,seller_id FROM order_items WHERE order_id=?",o.get("id")));return os;}
    @GetMapping("/admin/users")
    public List<Map<String,Object>> adminUsers(HttpSession session){admin(session);return db.queryForList("SELECT id,name,email,phone,role,active,created_at FROM users ORDER BY created_at DESC,id DESC");}
    @PatchMapping("/admin/users/{id}")
    public Map<String,Object> setUserActive(@PathVariable long id,@RequestHeader(name="X-ExamNest-Request", required=false) String guard,@RequestBody Map<String,Object>b,HttpSession session){requestGuard(guard);Map<String,Object>actor=admin(session);if(id==idOf(actor))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"You cannot disable your own admin account.");Map<String,Object>target;
        try{target=db.queryForMap("SELECT id,name,role,active FROM users WHERE id=?",id);}catch(Exception ex){throw new ResponseStatusException(HttpStatus.NOT_FOUND,"User not found.");}
        if("ADMIN".equals(target.get("role")))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"This screen can only activate/deactivate student accounts.");Object raw=b.get("active");if(!(raw instanceof Boolean active))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"active must be true or false.");db.update("UPDATE users SET active=? WHERE id=?",active,id);if(!active)db.update("UPDATE books SET listing_status='REMOVED' WHERE owner_id=? AND sold=FALSE",id);audit(session,active?"USER_ACTIVATED":"USER_DEACTIVATED","USER",id,"Admin changed student account access; deactivation also removes unsold listings from public browsing");return Map.of("id",id,"active",active);}
    @GetMapping("/admin/books")
    public List<Map<String,Object>> adminBooks(HttpSession session){admin(session);return db.queryForList("SELECT * FROM books ORDER BY created_at DESC,id DESC LIMIT 500").stream().map(this::bookRow).toList();}
    @PatchMapping("/admin/books/{id}")
    public Map<String,Object> moderateBook(@PathVariable long id,@RequestHeader(name="X-ExamNest-Request", required=false) String guard,@RequestBody Map<String,String>b,HttpSession session){requestGuard(guard);admin(session);Map<String,Object>r=book(id);String status=val(b,"status").toUpperCase(Locale.ROOT);if(!Set.of("ACTIVE","REMOVED").contains(status))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Status must be ACTIVE or REMOVED.");if(truth(r.get("sold")))throw new ResponseStatusException(HttpStatus.CONFLICT,"A sold book listing cannot be moderated until the order is resolved.");if("ACTIVE".equals(status)&&r.get("owner_id")!=null){List<Map<String,Object>> owners=db.queryForList("SELECT active FROM users WHERE id=?",r.get("owner_id"));if(!owners.isEmpty()&&!truth(owners.get(0).get("active")))throw new ResponseStatusException(HttpStatus.CONFLICT,"This seller account is disabled. Reactivate the account before restoring its listing.");}db.update("UPDATE books SET listing_status=? WHERE id=?",status,id);audit(session,"ADMIN_BOOK_"+status,"BOOK",id,"Admin moderated listing");return bookRow(book(id));}
    @GetMapping("/admin/audit")
    public List<Map<String,Object>> adminAudit(HttpSession session){admin(session);return db.queryForList("SELECT a.id,a.action,a.entity_type,a.entity_id,a.details,a.created_at,u.name AS actor_name,u.email AS actor_email FROM audit_logs a LEFT JOIN users u ON u.id=a.actor_user_id ORDER BY a.id DESC LIMIT 200");}
    @PatchMapping("/admin/orders/{id}")
    @Transactional
    public Map<String,Object> adminOrderStatus(@PathVariable long id,@RequestHeader(name="X-ExamNest-Request", required=false) String guard,@RequestBody Map<String,String>b,HttpSession session){requestGuard(guard);admin(session);Map<String,Object>o;
        try{o=db.queryForMap("SELECT * FROM orders WHERE id=? FOR UPDATE",id);}catch(Exception ex){throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Order not found.");}String from=String.valueOf(o.get("status")),to=val(b,"status");if(!ORDER_STATUSES.contains(to))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid order status.");if("Cancelled".equals(from)&&!"Cancelled".equals(to)&&!"Disputed".equals(to))throw new ResponseStatusException(HttpStatus.CONFLICT,"A cancelled order cannot be reopened; create a new order if needed.");if("Completed".equals(from)&&!"Completed".equals(to)&&!"Disputed".equals(to))throw new ResponseStatusException(HttpStatus.CONFLICT,"A completed order can only be moved to Disputed for review.");if("Completed".equals(to)&&!truth(o.get("paid")))throw new ResponseStatusException(HttpStatus.CONFLICT,"An order cannot be completed until the seller confirms payment receipt.");if("Cancelled".equals(to)&&("Completed".equals(from)||truth(o.get("paid"))))throw new ResponseStatusException(HttpStatus.CONFLICT,"A completed or paid order needs separate manual dispute/refund handling.");db.update("UPDATE orders SET status=?,payment_status=CASE WHEN ?='Cancelled' AND paid=FALSE THEN 'NOT_DUE' ELSE payment_status END WHERE id=?",to,to,id);if("Cancelled".equals(to))restockOrder(id);audit(session,"ADMIN_ORDER_STATUS","ORDER",id,from+" -> "+to);return Map.of("id",id,"status",to);}
}
