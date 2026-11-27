package com.examnest;

import java.util.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataSeeder implements CommandLineRunner {
    private static final String[] DEMO_SELLERS={"Priya","Arun","Meera","Karthik","Divya","Sanjay","Lakshmi","Ravi"};
    private final JdbcTemplate db; private final PasswordEncoder encoder;
    private final Map<String,Long> demoSellerIds=new LinkedHashMap<>();
    public DataSeeder(JdbcTemplate db, PasswordEncoder encoder) { this.db=db; this.encoder=encoder; }

    @Override public void run(String... args) {
        migrateExistingDatabase();
        ensureDemoSellerAccounts();
        linkLegacyCatalogueToDemoSellers();
        seedCatalogueTo500();
        Integer adminEmailExists=db.queryForObject("SELECT COUNT(*) FROM users WHERE email='admin@examnest.com'",Integer.class);
        if(adminEmailExists==0) {
            db.update("INSERT INTO users(name,email,phone,password_hash,role,active) VALUES(?,?,?,?, 'ADMIN', TRUE)","ExamNest Admin","admin@examnest.com","0000000000",encoder.encode("Admin@123"));
        } else {
            Integer adminRoleExists=db.queryForObject("SELECT COUNT(*) FROM users WHERE email='admin@examnest.com' AND role='ADMIN'",Integer.class);
            if(adminRoleExists==0) System.out.println("ExamNest setup note: admin@examnest.com already exists but is not an ADMIN. Verify that this is your intended local admin account, then update its role in MySQL Workbench if needed.");
        }
    }
    private String demoEmail(String name) { return "demo."+name.toLowerCase(Locale.ROOT)+"@examnest.local"; }
    private void ensureDemoSellerAccounts() {
        int phoneSuffix=1;
        for(String name:DEMO_SELLERS) {
            String email=demoEmail(name); List<Map<String,Object>> found=db.queryForList("SELECT id,role FROM users WHERE email=?",email); Long id=null;
            if(found.isEmpty()) {
                db.update("INSERT INTO users(name,email,phone,password_hash,role,active) VALUES(?,?,?,?, 'USER', TRUE)",name,email,"900000000"+phoneSuffix,encoder.encode("DemoSeller@123"));
                id=db.queryForObject("SELECT id FROM users WHERE email=?",Long.class,email);
            } else if("USER".equals(found.get(0).get("role"))) id=((Number)found.get(0).get("id")).longValue();
            if(id!=null) demoSellerIds.put(name,id);
            phoneSuffix++;
        }
    }
    private void addColumnIfMissing(String table,String column,String definition) {
        Integer n=db.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=? AND column_name=?",Integer.class,table,column);
        if(n==null||n==0) db.execute("ALTER TABLE "+table+" ADD COLUMN "+column+" "+definition);
    }
    private void migrateExistingDatabase() {
        addColumnIfMissing("users","active","BOOLEAN NOT NULL DEFAULT TRUE");
        addColumnIfMissing("books","listing_status","VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'");
        addColumnIfMissing("orders","payment_status","VARCHAR(30) NOT NULL DEFAULT 'PENDING'");
        addColumnIfMissing("order_items","seller_id","BIGINT NULL");
        // Legacy demo payment choices never went through an actual payment gateway.
        Integer migrated=db.queryForObject("SELECT COUNT(*) FROM app_migrations WHERE version='V2_OFFLINE_PAYMENT_AND_OWNERSHIP'",Integer.class);
        if(migrated==null || migrated==0) {
            // Prior versions automatically set paid=true for UPI/demo methods without seller confirmation.
            db.update("UPDATE orders SET paid=FALSE,payment_status='PENDING' WHERE payment_method IN ('UPI (demo)','Card (demo)','UPI directly to seller')");
            db.update("UPDATE orders SET payment_status=CASE WHEN paid=TRUE THEN 'CONFIRMED_BY_SELLER' ELSE 'PENDING' END WHERE payment_method NOT IN ('UPI (demo)','Card (demo)','UPI directly to seller')");
            db.update("UPDATE orders SET status='Ready for pickup' WHERE status IN ('Shipped','Out for delivery')");
            db.update("UPDATE orders SET status=CASE WHEN paid=TRUE THEN 'Completed' ELSE 'Ready for pickup' END WHERE status='Delivered'");
            db.update("INSERT INTO app_migrations(version) VALUES('V2_OFFLINE_PAYMENT_AND_OWNERSHIP')");
        }
    }
    private void linkLegacyCatalogueToDemoSellers() {
        // Older catalogue rows had display-only seller names and no account. Attach those seeded records to local demo seller accounts.
        for(String name:DEMO_SELLERS) {
            Long sellerId=demoSellerIds.get(name);
            if(sellerId!=null) db.update("UPDATE books SET owner_id=? WHERE owner_id IS NULL AND seller=?",sellerId,name);
        }
        // Backfill historical transaction line-items after catalogue ownership has been attached.
        db.update("UPDATE order_items oi JOIN books b ON b.id=oi.book_id SET oi.seller_id=b.owner_id WHERE oi.seller_id IS NULL AND b.owner_id IS NOT NULL");
    }

    private void seedCatalogueTo500() {
        Integer existing=db.queryForObject("SELECT COUNT(*) FROM books",Integer.class); int count=existing==null?0:existing;
        String[][] topics={{"NEET","Physics,Chemistry,Biology,Mock Tests"},{"JEE","Physics,Chemistry,Mathematics,Mock Tests"},{"UPSC","Polity,History,Geography,Economy,Environment,Ethics,CSAT,Current Affairs"},{"TNPSC","General Tamil,General Studies,Aptitude,TN History,Indian Polity"},{"SSC","Quantitative Aptitude,Reasoning,English,General Awareness"},{"Banking","Quantitative Aptitude,Reasoning,English,Computer Awareness,Banking Awareness"},{"GATE","Computer Science,Electronics,Mechanical,Civil,Engineering Maths"},{"CAT / MBA","Quant,DILR,VARC,GK for MBA"},{"Railways","Mathematics,Reasoning,General Science,General Awareness"},{"Class 10 & 12","Mathematics,Science,Physics,Chemistry,Biology,Accountancy,Tamil,English"},{"TET / CTET","Child Development,Pedagogy,Mathematics,EVS,English"}};
        String[] types={"Complete Guide","Previous Year Solved Papers","Practice Workbook","Quick Revision Notes","Mock Test Series","Concept Book"};
        int[] prices={650,450,400,250,500,550}; String[] conditions={"Like New","Good","Fair"}; double[] multipliers={.72,.58,.42};
        String[] sellers=DEMO_SELLERS; String[] cities={"Coimbatore","Chennai","Madurai","Trichy","Salem"};
        Random random=new Random(77); int sequence=existing;
        while(count<500) {
            String[] top=topics[sequence%topics.length]; String[] subjects=top[1].split(",");
            String sub=subjects[(sequence/topics.length)%subjects.length]; int j=sequence%types.length;
            int mrp=prices[j]+random.nextInt(150),ci=random.nextInt(3),edition=2022+random.nextInt(5),price=Math.max(49,(int)(mrp*multipliers[ci]));
            String title=top[0]+" "+sub+" - "+types[j]+((existing>0||sequence>=336)?" Practice Set "+(sequence-existing+1):"");
            String sellerName=sellers[random.nextInt(sellers.length)]; Long sellerId=demoSellerIds.get(sellerName);
            if(sellerId==null) {
                if(demoSellerIds.isEmpty()) throw new IllegalStateException("No available demo seller account. Check the reserved demo seller emails in the users table.");
                Map.Entry<String,Long> fallback=demoSellerIds.entrySet().iterator().next(); sellerName=fallback.getKey(); sellerId=fallback.getValue();
            }
            db.update("INSERT INTO books(topic,subject,type,title,edition_year,condition_name,mrp,price,seller,city,description,owner_id,listing_status) VALUES(?,?,?,?,?,?,?,?,?,?,?,?, 'ACTIVE')",
                top[0],sub,types[j],title,edition,conditions[ci],mrp,price,sellerName,cities[random.nextInt(cities.length)],conditions[ci]+", "+edition+" edition. Pages intact.",sellerId);
            count++;sequence++;
        }
        if(existing<500) System.out.println("Catalogue contains "+count+" books (sample catalogue seeded to 500). ");
    }
}
