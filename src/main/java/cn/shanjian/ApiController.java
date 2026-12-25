package cn.shanjian;

import java.util.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static cn.shanjian.CampusService.*;

@RestController @RequestMapping("/api")
public class ApiController {
    final CampusService s;final PasswordEncoder encoder;final boolean demo;
    ApiController(CampusService s,PasswordEncoder encoder,@Value("${app.demo}")boolean demo){this.s=s;this.encoder=encoder;this.demo=demo;}
    @GetMapping("/config") Object config(){return Map.of("demo",demo,"name","膳见校园","version","0.1.0");}
    @GetMapping("/auth/csrf") Object csrf(CsrfToken t){return Map.of("token",t.getToken(),"headerName",t.getHeaderName());}
    @GetMapping("/auth/me") Object me(Authentication a){return a==null?Map.of("authenticated",false):Map.of("authenticated",true,"user",s.actor(a));}
    record Register(String username,String nickname,String password){}
    @PostMapping("/auth/register") ResponseEntity<?> register(@RequestBody Register b){
        if(b.username==null||!b.username.matches("\\d{8,14}"))throw bad("学号需为8～14位数字");
        text(b.nickname,2,20,"昵称");text(b.password,8,64,"密码");
        s.jdbc().update("INSERT INTO app_user(username,password_hash,nickname,role) VALUES(?,?,?,'STUDENT')",b.username,encoder.encode(b.password),b.nickname.strip());
        return ResponseEntity.status(201).body(Map.of("message","注册成功，请登录；校园身份尚未核验"));
    }
    @GetMapping("/dishes") Object dishes(@RequestParam(required=false)String q,@RequestParam(required=false)String canteen,@RequestParam(required=false)String category){return s.dishes(q,canteen,category);}
    @GetMapping("/dishes/{id}") Object dish(@PathVariable long id){return s.detail(id);}
    @GetMapping("/rankings") Object rankings(){return s.dishes(null,null,null).stream().filter(x->x.get("avg_score")!=null).sorted(Comparator.<Map<String,Object>>comparingDouble(x->((Number)x.get("avg_score")).doubleValue()).reversed().thenComparing(Comparator.comparingLong((Map<String,Object>x)->number(x,"review_count")).reversed()).thenComparingLong(x->number(x,"id"))).limit(10).toList();}
    @PostMapping("/reviews") ResponseEntity<?> submit(Authentication a,@RequestBody Draft b,@RequestHeader("Idempotency-Key")String key){var r=s.submit(s.actor(a),b,key);return ResponseEntity.status(Boolean.TRUE.equals(r.get("replayed"))?200:201).body(r);}
    @GetMapping("/me/reviews") Object myReviews(Authentication a){return s.reviews("r.user_id=?",number(s.actor(a),"id"));}
    @PatchMapping("/reviews/{id}") Object edit(Authentication a,@PathVariable long id,@RequestBody Draft b){s.edit(s.actor(a),id,b,false);return Map.of("message","已修改，等待重新审核");}
    @DeleteMapping("/reviews/{id}") Object withdraw(Authentication a,@PathVariable long id){s.edit(s.actor(a),id,null,true);return Map.of("message","评价已撤回");}
    record TextBody(String content){}
    @GetMapping("/merchant/reviews") Object merchant(Authentication a){return s.reviews("d.stall_id=? AND r.status='PUBLISHED'",s.actor(a).get("stall_id"));}
    @PostMapping("/merchant/reviews/{id}/reply") Object reply(Authentication a,@PathVariable long id,@RequestBody TextBody b){s.reply(s.actor(a),id,b.content);return Map.of("message","回复已发布");}
    record TicketBody(long reviewId,String kind,String category,String detail){}
    @PostMapping("/tickets") Object ticket(Authentication a,@RequestBody TicketBody b){return s.ticket(s.actor(a),b.reviewId,b.kind,b.category,b.detail);}
    @GetMapping("/me/tickets") Object tickets(Authentication a){return s.tickets(s.actor(a),false);}
    @GetMapping("/admin/reviews") Object pending(Authentication a){var u=s.actor(a);return "MANAGER".equals(str(u,"role"))?s.reviews("r.status='PENDING' AND d.canteen_id=?",u.get("canteen_id")):s.reviews("r.status='PENDING'");}
    record Decision(String verdict,String reason){}
    @PostMapping("/admin/reviews/{id}/audit") Object audit(Authentication a,@PathVariable long id,@RequestBody Decision b){s.audit(s.actor(a),id,b.verdict,b.reason);return Map.of("message","审核已完成");}
    @GetMapping("/admin/tickets") Object adminTickets(Authentication a){return s.tickets(s.actor(a),true);}
    @PostMapping("/admin/tickets/{id}/resolve") Object resolve(Authentication a,@PathVariable long id,@RequestBody Decision b){s.resolve(s.actor(a),id,b.verdict,b.reason);return Map.of("message","反馈已处理");}
    @GetMapping("/stats") Object stats(Authentication a){var u=s.actor(a);s.role(u,"ADMIN","MANAGER","MERCHANT");return s.stats(u);}
    @GetMapping(value="/stats/export",produces="text/csv;charset=UTF-8") ResponseEntity<byte[]> export(Authentication a){
        var u=s.actor(a);s.role(u,"ADMIN","MANAGER","MERCHANT");var data=s.stats(u);
        StringBuilder out=new StringBuilder("\uFEFF菜品,食堂,档口,评价数,平均分,已回复评价数\r\n");
        for(var row:(List<Map<String,Object>>)data.get("rows")){for(String k:List.of("name","canteen","stall","review_count","avg_score","replied_count")){String v=Objects.toString(row.get(k),"");if(v.matches("^[=+@\\-].*"))v="'"+v;out.append('"').append(v.replace("\"","\"\"")).append("\",");}out.setLength(out.length()-1);out.append("\r\n");}
        s.log(u,"stats.export",0,"近30天统计CSV");return ResponseEntity.ok().header("Content-Disposition","attachment; filename=shanjian-stats.csv").body(out.toString().getBytes(StandardCharsets.UTF_8));
    }
    @GetMapping("/admin/dishes") Object adminDishes(Authentication a){var u=s.actor(a);return "MANAGER".equals(str(u,"role"))?s.jdbc().queryForList("SELECT * FROM dish WHERE canteen_id=? ORDER BY id",u.get("canteen_id")):s.jdbc().queryForList("SELECT * FROM dish ORDER BY id");}
    record DishBody(String name,long canteenId,String canteen,long stallId,String stall,String category,BigDecimal price,String description,String emoji,boolean available){}
    @PostMapping("/admin/dishes") Object addDish(Authentication a,@RequestBody DishBody b){var u=s.actor(a);s.role(u,"ADMIN");validateDish(b);s.jdbc().update("INSERT INTO dish(name,canteen_id,canteen,stall_id,stall,category,price,description,emoji,available) VALUES(?,?,?,?,?,?,?,?,?,?)",b.name,b.canteenId,b.canteen,b.stallId,b.stall,b.category,b.price,b.description,b.emoji,b.available);s.log(u,"dish.create",0,b.name);return Map.of("message","菜品已添加");}
    @PutMapping("/admin/dishes/{id}") Object updateDish(Authentication a,@PathVariable long id,@RequestBody DishBody b){var u=s.actor(a);var d=s.one("SELECT * FROM dish WHERE id=?",id);s.scope(u,d);validateDish(b);if("MANAGER".equals(str(u,"role"))&&(number(d,"canteen_id")!=b.canteenId||number(d,"stall_id")!=b.stallId))throw forbidden();s.jdbc().update("UPDATE dish SET name=?,canteen_id=?,canteen=?,stall_id=?,stall=?,category=?,price=?,description=?,emoji=?,available=? WHERE id=?",b.name,b.canteenId,b.canteen,b.stallId,b.stall,b.category,b.price,b.description,b.emoji,b.available,id);s.log(u,"dish.update",id,b.name);return Map.of("message","菜品已更新");}
    void validateDish(DishBody b){text(b.name,1,80,"菜名");text(b.canteen,1,40,"食堂");text(b.stall,1,40,"档口");text(b.category,1,20,"分类");text(b.description,1,300,"介绍");text(b.emoji,1,4,"图标");if(b.price==null||b.price.signum()<=0||b.price.compareTo(new BigDecimal("999.99"))>0||b.price.scale()>2||b.canteenId<1||b.stallId<1)throw bad("价格需为0～999.99元，且食堂/档口编号为正整数");}
    @GetMapping("/admin/logs") Object logs(Authentication a){s.role(s.actor(a),"ADMIN");return s.jdbc().queryForList("SELECT id,action,object_id,detail,created_at FROM audit_log ORDER BY id DESC LIMIT 100");}
}
