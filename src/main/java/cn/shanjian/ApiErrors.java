package cn.shanjian;
import java.util.Map;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingRequestHeaderException;
@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(ResponseStatusException.class) ResponseEntity<?> expected(ResponseStatusException e){return ResponseEntity.status(e.getStatusCode()).body(Map.of("message",e.getReason()==null?"请求失败":e.getReason()));}
    @ExceptionHandler(DataIntegrityViolationException.class) ResponseEntity<?> duplicate(Exception e){return ResponseEntity.status(409).body(Map.of("message","账号或有效评价已存在，请刷新后重试"));}
    @ExceptionHandler({HttpMessageNotReadableException.class,MissingRequestHeaderException.class,IllegalArgumentException.class}) ResponseEntity<?> invalid(Exception e){return ResponseEntity.badRequest().body(Map.of("message","输入格式不正确或缺少必填字段"));}
    @ExceptionHandler(MaxUploadSizeExceededException.class) ResponseEntity<?> tooLarge(Exception e){return ResponseEntity.status(413).body(Map.of("message","图片不能超过5MB"));}
    @ExceptionHandler(Exception.class) ResponseEntity<?> unexpected(Exception e){String id=UUID.randomUUID().toString();LoggerFactory.getLogger(getClass()).error("Request failed traceId={}",id,e);return ResponseEntity.internalServerError().body(Map.of("message","服务暂时不可用，请稍后重试","traceId",id));}
}
