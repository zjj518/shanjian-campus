package cn.shanjian;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CampusService {
    final JdbcTemplate db;
    public CampusService(JdbcTemplate db){this.db=db;}
    public JdbcTemplate jdbc(){return db;}
    static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
    static ResponseStatusException forbidden(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"无权访问这条数据");}
    static long number(Map<String,Object> m,String key){return ((Number)m.get(key)).longValue();}
    static String str(Map<String,Object> m,String key){return Objects.toString(m.get(key),"");}
    Map<String,Object> one(String sql,Object... args){return db.queryForList(sql,args).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"记录不存在"));}
    Map<String,Object> actor(Authentication a){
        if(a==null||!a.isAuthenticated()||"anonymousUser".equals(a.getName()))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"请先登录");
        return one("SELECT id,username,nickname,role,stall_id,canteen_id FROM app_user WHERE username=? AND enabled=TRUE",a.getName());
    }
    void role(Map<String,Object> u,String... roles){if(!Arrays.asList(roles).contains(str(u,"role")))throw forbidden();}
    void scope(Map<String,Object> u,Map<String,Object> dish){
        String role=str(u,"role");
        if("MERCHANT".equals(role)&&!Objects.equals(u.get("stall_id"),dish.get("stall_id")))throw forbidden();
        if("MANAGER".equals(role)&&!Objects.equals(u.get("canteen_id"),dish.get("canteen_id")))throw forbidden();
    }
    void log(Map<String,Object> u,String action,long id,String detail){db.update("INSERT INTO audit_log(actor_id,action,object_id,detail) VALUES(?,?,?,?)",number(u,"id"),action,id,detail);}
    public List<Map<String,Object>> dishes(String q,String canteen,String category){
        String sql="SELECT d.*, (SELECT COUNT(*) FROM review r WHERE r.dish_id=d.id AND r.status='PUBLISHED' AND r.created_at>=?) review_count, (SELECT AVG(CAST(r.score AS DECIMAL(10,2))) FROM review r WHERE r.dish_id=d.id AND r.status='PUBLISHED' AND r.created_at>=?) avg_score FROM dish d WHERE d.available=TRUE";
        List<Object> args=new ArrayList<>(List.of(Timestamp.valueOf(LocalDateTime.now().minusDays(30)),Timestamp.valueOf(LocalDateTime.now().minusDays(30))));
        if(q!=null&&!q.isBlank()){sql+=" AND (d.name LIKE ? OR d.description LIKE ? OR d.stall LIKE ?)";String s="%"+q.strip()+"%";args.addAll(List.of(s,s,s));}
        if(canteen!=null&&!canteen.isBlank()){sql+=" AND d.canteen=?";args.add(canteen);}
        if(category!=null&&!category.isBlank()){sql+=" AND d.category=?";args.add(category);}
        List<Map<String,Object>> rows=db.queryForList(sql+" ORDER BY d.id LIMIT 300",args.toArray());
        rows.forEach(r->{if(number(r,"review_count")<5)r.put("avg_score",null);});return rows;
    }
    public Map<String,Object> detail(long id){
        Map<String,Object> d=dishes(null,null,null).stream().filter(x->number(x,"id")==id).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"菜品不存在或已下架"));
        d.put("reviews",reviews("r.dish_id=? AND r.status='PUBLISHED'",id));return d;
    }
    public List<Map<String,Object>> reviews(String where,Object... args){
        List<Map<String,Object>> rows=db.queryForList("SELECT r.id,r.dish_id,r.score,r.content,r.meal_period,r.status,r.reason,r.image_key,r.created_at,d.name dish_name,d.canteen,d.stall,d.stall_id,d.canteen_id FROM review r JOIN dish d ON d.id=r.dish_id WHERE "+where+" ORDER BY r.created_at DESC,r.id DESC LIMIT 100",args);
        for(var r:rows){r.put("anon_name","校园食客");r.put("replies",db.queryForList("SELECT id,content,created_at FROM reply WHERE review_id=? ORDER BY id",r.get("id")));}
        return rows;
    }
    static String text(String value,int min,int max,String label){
        if(value==null)throw bad(label+"不能为空");String s=value.strip();int len=s.codePointCount(0,s.length());
        if(len<min||len>max)throw bad(label+"需为"+min+"～"+max+"字");return s;
    }
    public record Draft(long dishId,int score,String content,String mealPeriod,String imageKey){}
    void validate(Draft d){
        if(d.score<1||d.score>5)throw bad("评分必须是1～5星整数");text(d.content,10,500,"评价正文");
        if(d.mealPeriod==null||!List.of("早餐","午餐","晚餐","夜宵").contains(d.mealPeriod))throw bad("请选择就餐时段");
    }
    void imageOwner(String key,long uid){if(key!=null&&!key.isBlank()&&db.queryForObject("SELECT COUNT(*) FROM media WHERE media_key=? AND user_id=?",Integer.class,key,uid)==0)throw bad("图片不存在或不属于当前账号");}
    @Transactional public Map<String,Object> submit(Map<String,Object> u,Draft d,String key){
        role(u,"STUDENT");long uid=number(u,"id");text(key,8,80,"提交标识");
        db.queryForList("SELECT id FROM app_user WHERE id=? FOR UPDATE",uid);
        var prior=db.queryForList("SELECT id,status FROM review WHERE user_id=? AND idempotency_key=?",uid,key);
        if(!prior.isEmpty()){var result=prior.get(0);result.put("replayed",true);return result;}
        validate(d);imageOwner(d.imageKey,uid);
        one("SELECT id FROM dish WHERE id=? AND available=TRUE",d.dishId);
        if(db.queryForObject("SELECT COUNT(*) FROM review WHERE user_id=? AND dish_id=? AND active_day=?",Integer.class,uid,d.dishId,LocalDate.now())>0)throw bad("今天已评价过这道菜，请修改已有评价");
        db.update("INSERT INTO review(dish_id,user_id,score,content,meal_period,image_key,active_day,idempotency_key) VALUES(?,?,?,?,?,?,?,?)",d.dishId,uid,d.score,d.content.strip(),d.mealPeriod,d.imageKey,LocalDate.now(),key);
        var r=one("SELECT id,status FROM review WHERE user_id=? AND idempotency_key=?",uid,key);log(u,"review.create",number(r,"id"),"等待人工审核");r.put("replayed",false);return r;
    }
    @Transactional public void edit(Map<String,Object> u,long id,Draft d,boolean withdraw){
        role(u,"STUDENT");db.queryForList("SELECT id FROM app_user WHERE id=? FOR UPDATE",number(u,"id"));
        var r=one("SELECT * FROM review WHERE id=? FOR UPDATE",id);if(number(r,"user_id")!=number(u,"id"))throw forbidden();
        if(((Timestamp)r.get("created_at")).toLocalDateTime().isBefore(LocalDateTime.now().minusHours(24)))throw bad("已超过24小时修改窗口");
        if(!List.of("PENDING","PUBLISHED","REJECTED").contains(str(r,"status")))throw bad("当前状态不能修改或撤回");
        if(withdraw){db.update("UPDATE review SET status='DELETED',active_day=NULL,updated_at=CURRENT_TIMESTAMP WHERE id=?",id);}
        else{validate(d);imageOwner(d.imageKey,number(u,"id"));db.update("UPDATE review SET score=?,content=?,meal_period=?,image_key=?,status='PENDING',reason=NULL,active_day=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",d.score,d.content.strip(),d.mealPeriod,d.imageKey,((Timestamp)r.get("created_at")).toLocalDateTime().toLocalDate(),id);}
        log(u,withdraw?"review.withdraw":"review.edit",id,"作者操作");
    }
    @Transactional public void audit(Map<String,Object> u,long id,String verdict,String reason){
        role(u,"ADMIN","MANAGER");var r=one("SELECT * FROM review WHERE id=? FOR UPDATE",id);scope(u,one("SELECT * FROM dish WHERE id=?",r.get("dish_id")));
        if(!"PENDING".equals(str(r,"status")))throw new ResponseStatusException(HttpStatus.CONFLICT,"评价已被处理，请刷新");
        if(verdict==null||!List.of("PUBLISHED","REJECTED").contains(verdict))throw bad("无效审核结论");String note=text(reason,2,300,"审核理由");
        db.update("UPDATE review SET status=?,reason=?,active_day=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",verdict,note,"PUBLISHED".equals(verdict)?r.get("active_day"):null,id);log(u,"review.audit",id,verdict+"："+note);
    }
    @Transactional public void reply(Map<String,Object> u,long id,String content){
        role(u,"MERCHANT");String value=text(content,1,300,"回复");if(value.matches("(?is).*https?://.*"))throw bad("回复不能包含外链");
        var r=one("SELECT * FROM review WHERE id=? FOR UPDATE",id);scope(u,one("SELECT * FROM dish WHERE id=?",r.get("dish_id")));
        if(!"PUBLISHED".equals(str(r,"status")))throw bad("只能回复已发布的评价");
        if(db.queryForObject("SELECT COUNT(*) FROM reply WHERE review_id=? AND created_at>=?",Integer.class,id,Timestamp.valueOf(LocalDateTime.now().minusHours(24)))>=3)throw bad("同一评价24小时最多回复3条");
        db.update("INSERT INTO reply(review_id,merchant_id,content) VALUES(?,?,?)",id,number(u,"id"),value);log(u,"review.reply",id,"商户公开回复");
    }
    @Transactional public Map<String,Object> ticket(Map<String,Object> u,long id,String kind,String category,String detail){
        if(kind==null||!List.of("REPORT","APPEAL").contains(kind))throw bad("无效反馈类型");
        String note=text(detail,"APPEAL".equals(kind)?20:5,500,"说明");text(category,2,30,"问题类型");
        var r=one("SELECT * FROM review WHERE id=? FOR UPDATE",id);
        if("APPEAL".equals(kind)){role(u,"MERCHANT");scope(u,one("SELECT * FROM dish WHERE id=?",r.get("dish_id")));if(!List.of("PUBLISHED","HIDDEN").contains(str(r,"status")))throw bad("当前评价不能申诉");}
        else if(!"PUBLISHED".equals(str(r,"status")))throw bad("只能举报已发布评价");
        var old=db.queryForList("SELECT id FROM ticket WHERE user_id=? AND review_id=? AND kind=? AND status='OPEN'",number(u,"id"),id,kind);
        if(!old.isEmpty())return old.get(0);
        db.update("INSERT INTO ticket(review_id,user_id,kind,category,detail) VALUES(?,?,?,?,?)",id,number(u,"id"),kind,category,note);log(u,"ticket.create",id,kind);
        return one("SELECT id FROM ticket WHERE user_id=? AND review_id=? AND kind=? AND status='OPEN'",number(u,"id"),id,kind);
    }
    @Transactional public void resolve(Map<String,Object> u,long id,String action,String reason){
        role(u,"ADMIN","MANAGER");var t=one("SELECT * FROM ticket WHERE id=? FOR UPDATE",id);var r=one("SELECT * FROM review WHERE id=? FOR UPDATE",t.get("review_id"));scope(u,one("SELECT * FROM dish WHERE id=?",r.get("dish_id")));
        if(!"OPEN".equals(str(t,"status")))throw new ResponseStatusException(HttpStatus.CONFLICT,"反馈已处理");
        if(action==null||!List.of("HIDE","RESTORE","DISMISS").contains(action))throw bad("无效处理结论");String note=text(reason,2,300,"处理理由");
        if("HIDE".equals(action)){if(!"PUBLISHED".equals(str(r,"status")))throw bad("只能隐藏已发布评价");db.update("UPDATE review SET status='HIDDEN',reason=?,active_day=NULL,updated_at=CURRENT_TIMESTAMP WHERE id=?",note,r.get("id"));}
        if("RESTORE".equals(action)){if(!"APPEAL".equals(str(t,"kind"))||!"HIDDEN".equals(str(r,"status")))throw bad("只能通过申诉恢复已隐藏评价");db.update("UPDATE review SET status='PUBLISHED',reason=?,active_day=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",note,((Timestamp)r.get("created_at")).toLocalDateTime().toLocalDate(),r.get("id"));}
        db.update("UPDATE ticket SET status='CLOSED',resolution=?,handler_id=?,resolved_at=CURRENT_TIMESTAMP WHERE id=?",action+"："+note,number(u,"id"),id);log(u,"ticket.resolve",id,action+"："+note);
    }
    public List<Map<String,Object>> tickets(Map<String,Object> u,boolean admin){
        String sql="SELECT t.id,t.review_id,t.kind,t.category,t.detail,t.status,t.resolution,t.created_at,d.name dish_name,r.content review_content FROM ticket t JOIN review r ON t.review_id=r.id JOIN dish d ON d.id=r.dish_id WHERE 1=1";
        List<Object> args=new ArrayList<>();if(!admin){sql+=" AND t.user_id=?";args.add(number(u,"id"));}else if("MANAGER".equals(str(u,"role"))){sql+=" AND d.canteen_id=?";args.add(u.get("canteen_id"));}
        return db.queryForList(sql+" ORDER BY CASE WHEN t.category='食品安全' THEN 0 ELSE 1 END,t.id DESC LIMIT 100",args.toArray());
    }
    public Map<String,Object> stats(Map<String,Object> u){
        String where="r.status='PUBLISHED' AND r.created_at>=?";List<Object> args=new ArrayList<>(List.of(Timestamp.valueOf(LocalDateTime.now().minusDays(30))));
        if("MERCHANT".equals(str(u,"role"))){where+=" AND d.stall_id=?";args.add(u.get("stall_id"));}
        if("MANAGER".equals(str(u,"role"))){where+=" AND d.canteen_id=?";args.add(u.get("canteen_id"));}
        var rows=db.queryForList("SELECT d.id,d.name,d.canteen,d.stall,COUNT(r.id) review_count,ROUND(AVG(CAST(r.score AS DECIMAL(10,2))),2) avg_score,SUM(CASE WHEN EXISTS(SELECT 1 FROM reply rp WHERE rp.review_id=r.id) THEN 1 ELSE 0 END) replied_count FROM review r JOIN dish d ON r.dish_id=d.id WHERE "+where+" GROUP BY d.id,d.name,d.canteen,d.stall ORDER BY avg_score DESC,review_count DESC,d.id",args.toArray());
        long count=rows.stream().mapToLong(x->number(x,"review_count")).sum(),replied=rows.stream().mapToLong(x->number(x,"replied_count")).sum();
        return Map.of("rows",rows,"reviewCount",count,"replyRate",count==0?0:Math.round(1000.0*replied/count)/10.0,"period","近30天","updatedAt",LocalDateTime.now().toString());
    }
}
