package cn.shanjian;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import static cn.shanjian.CampusService.*;

@RestController @RequestMapping("/api/media")
public class MediaController {
    final CampusService s;final Path root;
    MediaController(CampusService s,@Value("${app.upload-dir}")String path){this.s=s;root=Path.of(path).toAbsolutePath().normalize();}
    @PostMapping Object upload(Authentication a,@RequestParam("file")MultipartFile file) throws IOException {
        var user=s.actor(a);s.role(user,"STUDENT");
        if(file.isEmpty()||file.getSize()>5*1024*1024)throw bad("图片需为1字节～5MiB");
        String format;
        try(ImageInputStream input=ImageIO.createImageInputStream(file.getInputStream())){
            var it=ImageIO.getImageReaders(input);if(!it.hasNext())throw bad("仅支持真实的JPG或PNG图片");
            ImageReader reader=it.next();try{reader.setInput(input);format=reader.getFormatName().toLowerCase(Locale.ROOT);if(!List.of("jpeg","jpg","png").contains(format))throw bad("仅支持JPG或PNG图片");if((long)reader.getWidth(0)*reader.getHeight(0)>25_000_000)throw bad("图片像素过大，请压缩后上传");}finally{reader.dispose();}
        }
        String ext=format.equals("png")?"png":"jpg";String key=UUID.randomUUID()+"."+ext;Files.createDirectories(root);
        // Re-encode: drop metadata and reject undecodable image data.
        var decoded=ImageIO.read(file.getInputStream());if(decoded==null)throw bad("图片无法读取");ImageIO.write(decoded,ext,root.resolve(key).toFile());
        try{s.jdbc().update("INSERT INTO media(media_key,user_id,mime) VALUES(?,?,?)",key,number(user,"id"),"image/"+(ext.equals("jpg")?"jpeg":"png"));}catch(RuntimeException e){Files.deleteIfExists(root.resolve(key));throw e;}
        return Map.of("key",key,"url","/api/media/"+key);
    }
    @GetMapping("/{key}") ResponseEntity<byte[]> image(Authentication a,@PathVariable String key) throws IOException {
        if(!key.matches("[0-9a-f-]{36}\\.(jpg|png)"))throw bad("图片标识不正确");
        var m=s.one("SELECT * FROM media WHERE media_key=?",key);
        boolean published=s.jdbc().queryForObject("SELECT COUNT(*) FROM review WHERE image_key=? AND status='PUBLISHED'",Integer.class,key)>0;
        if(!published){if(a==null)throw forbidden();var u=s.actor(a);boolean owner=number(u,"id")==number(m,"user_id");boolean admin="ADMIN".equals(str(u,"role"));boolean manager="MANAGER".equals(str(u,"role"))&&s.jdbc().queryForObject("SELECT COUNT(*) FROM review r JOIN dish d ON r.dish_id=d.id WHERE r.image_key=? AND d.canteen_id=?",Integer.class,key,u.get("canteen_id"))>0;if(!owner&&!admin&&!manager)throw forbidden();}
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(str(m,"mime"))).body(Files.readAllBytes(root.resolve(key)));
    }
}
