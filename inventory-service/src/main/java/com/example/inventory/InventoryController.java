package com.example.inventory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.apache.seata.core.context.RootContext;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.Map;
@RestController
@RequestMapping("/internal/inventory")
public class InventoryController {
 private final JdbcTemplate jdbc;
 public InventoryController(JdbcTemplate jdbc) {this.jdbc=jdbc;}
 public record Deduction(@NotNull @Positive Long bookId,@Min(1) int quantity) {}
 // 使用带库存下限的 UPDATE 原子扣减库存。库存不足时更新不到记录并返回冲突。
 @PostMapping("/deduct") @Transactional
 public Map<String,Object> deduct(@Valid @RequestBody Deduction request) {
  int n=jdbc.update("UPDATE inventory SET stock=stock-? WHERE book_id=? AND stock>=?",request.quantity(),request.bookId(),request.quantity());
  if(n!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Insufficient stock");
  LoggerFactory.getLogger(getClass()).info("INVENTORY_DEDUCT book={} quantity={} xid={}",request.bookId(),request.quantity(),RootContext.getXID());
  return Map.of("success",true,"xid",RootContext.getXID());
 }
 public record Stock(@NotNull @Positive Long bookId,@Min(0) int stock) {}
 @PostMapping("/stock") @Transactional
 public Map<String,Object> stock(@Valid @RequestBody Stock request) {
  Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM inventory WHERE book_id=?",Integer.class,request.bookId());
  if(count==0) jdbc.update("INSERT INTO inventory(book_id,stock) VALUES(?,?)",request.bookId(),request.stock());
  else jdbc.update("UPDATE inventory SET stock=? WHERE book_id=?",request.stock(),request.bookId());
  return Map.of("success",true);
 }
 // Read all quantities for a page in one parameterized query.
 @PostMapping("/batch")
 public Map<Long,Integer> batch(@RequestBody java.util.List<Long> ids) {
  if(ids.isEmpty() || ids.size()>100 || ids.stream().anyMatch(id -> id==null || id<=0))
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  String params=String.join(",",java.util.Collections.nCopies(ids.size(),"?"));
  var result=new java.util.HashMap<Long,Integer>();
  jdbc.query("SELECT book_id,stock FROM inventory WHERE book_id IN ("+params+")",
      rs -> { result.put(rs.getLong(1),rs.getInt(2)); }, ids.toArray());
  return result;
 }
 @DeleteMapping("/{id}") @Transactional
 public void remove(@PathVariable long id) {
  jdbc.update("DELETE FROM inventory WHERE book_id=?",id);
 }
 @GetMapping("/{id}") public Map<String,Object> get(@PathVariable long id) {
  return jdbc.queryForMap("SELECT book_id,stock FROM inventory WHERE book_id=?",id);
 }
}
