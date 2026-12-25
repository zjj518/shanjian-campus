package cn.shanjian;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.sql.Timestamp;

@Component
public class SeedData implements CommandLineRunner {
    final JdbcTemplate db;final PasswordEncoder encoder;final boolean demo;final String bootstrap;
    SeedData(JdbcTemplate db,PasswordEncoder encoder,@Value("${app.demo}")boolean demo,@Value("${app.bootstrap-password}")String bootstrap){this.db=db;this.encoder=encoder;this.demo=demo;this.bootstrap=bootstrap;}
    @Override @Transactional public void run(String... args){
        if(db.queryForObject("SELECT COUNT(*) FROM app_user",Integer.class)>0)return;
        if(!demo){if(!bootstrap.isBlank()){if(bootstrap.length()<12)throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD must have at least 12 characters");user("admin",bootstrap,"系统管理员","ADMIN",null,null);}return;}
        user("student","Student123!","小膳同学","STUDENT",null,null);
        user("merchant","Merchant123!","禾香小炒店长","MERCHANT",1L,1L);
        user("admin","Admin123!","校园管理员","ADMIN",null,null);
        user("manager","Manager123!","第一食堂管理方","MANAGER",null,1L);
        String[][] dishes={
            {"宫保鸡丁盖饭","第一食堂","禾香小炒","家常菜","13.00","鸡丁鲜嫩，花生酥脆。微辣下饭，现炒出锅。","🍛","1","1"},
            {"番茄炒蛋盖饭","第一食堂","禾香小炒","家常菜","10.00","酸甜番茄配蓬松鸡蛋，忙碌课间的一份家常。","🍅","1","1"},
            {"香菇滑鸡饭","第一食堂","禾香小炒","家常菜","14.00","香菇与鸡肉的鲜香，配上热腾腾的米饭。","🍲","1","1"},
            {"兰州牛肉面","第一食堂","一碗好面","面食","14.00","清汤、萝卜、牛肉与劲道面条，辣椒单独添加。","🍜","1","2"},
            {"葱油拌面","第一食堂","一碗好面","面食","9.00","慢熬葱油与细面拌匀，简单的一碗也认真做。","🥢","1","2"},
            {"黑椒鸡腿饭","第二食堂","炙味厨房","盖饭","16.00","大块鸡腿肉与黑椒酱，搭配时蔬与米饭。","🍗","2","3"},
            {"金黄咖喱鸡饭","第二食堂","炙味厨房","盖饭","15.00","温和咖喱包裹土豆与鸡块，浓郁但不辛辣。","🍛","2","3"},
            {"鲜蔬鸡肉沙拉","第二食堂","轻食日记","轻食","18.00","当日鲜蔬搭配鸡胸肉，酱汁分装，清爽一餐。","🥗","2","4"},
            {"玉米鲜肉水饺","第三食堂","北方饺子铺","面食","12.00","玉米的清甜与鲜肉融合，现煮十二只。","🥟","3","5"},
            {"香煎锅贴","第三食堂","北方饺子铺","面食","11.00","底部金黄焦脆，内馅鲜香，附送清汤。","🥟","3","5"},
            {"紫米豆浆早餐","第三食堂","清晨食光","早餐","6.00","温热紫米粥与现磨豆浆，开启充实的一天。","🥣","3","6"},
            {"鸡蛋蔬菜三明治","第三食堂","清晨食光","早餐","8.00","鸡蛋、生菜与柔软吐司，方便带走的早餐。","🥪","3","6"}
        };
        for(String[] d:dishes)db.update("INSERT INTO dish(name,canteen,stall,category,price,description,emoji,canteen_id,stall_id) VALUES(?,?,?,?,?,?,?,?,?)",d[0],d[1],d[2],d[3],new java.math.BigDecimal(d[4]),d[5],d[6],Long.parseLong(d[7]),Long.parseLong(d[8]));
        // Historical fixture identities are disabled and cannot sign in.
        for(int i=0;i<8;i++)user("fixture"+i,"unused-fixture-"+java.util.UUID.randomUUID(),"演示食客","STUDENT",null,null);
        db.update("UPDATE app_user SET enabled=FALSE WHERE username LIKE 'fixture%'");
        String[] contents={"这道菜味道不错，分量很足，下课后来一份正合适。","出餐速度比较快，整体口味清淡，价格也能接受。","今天刚尝试这道菜，口感很好，希望保持这个水准。","饭点来需要等一会儿，热乎乎的味道很不错。"};
        for(long dish=1;dish<=12;dish++)for(int i=0;i<8;i++){
            long uid=db.queryForObject("SELECT id FROM app_user WHERE username=?",Long.class,"fixture"+i);
            LocalDateTime time=LocalDateTime.now().minusDays(i+1).withHour(12).withMinute(15);
            db.update("INSERT INTO review(dish_id,user_id,score,content,meal_period,status,active_day,idempotency_key,created_at,updated_at) VALUES(?,?,?,?,?,'PUBLISHED',?,?,?,?)",dish,uid,(dish+i)%5==0?3:((dish+i)%3==0?4:5),contents[i%4],"午餐",time.toLocalDate(),"seed-"+dish+"-"+i,Timestamp.valueOf(time),Timestamp.valueOf(time));
        }
    }
    void user(String username,String password,String nickname,String role,Long stall,Long canteen){db.update("INSERT INTO app_user(username,password_hash,nickname,role,stall_id,canteen_id) VALUES(?,?,?,?,?,?)",username,encoder.encode(password),nickname,role,stall,canteen);}
}
