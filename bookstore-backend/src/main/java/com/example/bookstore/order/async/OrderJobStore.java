package com.example.bookstore.order.async;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;

@Component
@ConditionalOnProperty(name="coursework.enabled", havingValue="true")
public class OrderJobStore {
    final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public OrderJobStore(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc=jdbc; this.mapper=mapper; }
    public void create(String id, long userId, String payload) {
        jdbc.update("INSERT INTO order_job(id,user_id,payload,status) VALUES(?,?,?,'QUEUED')",id,userId,payload);
    }
    public Map<String,Object> get(String id) {
        var rows=jdbc.queryForList("SELECT id,user_id AS userId,status,result,error FROM order_job WHERE id=?",id);
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Queue ID not found");
        var row=rows.getFirst();
        if(row.get("result")!=null) try { row.put("order",mapper.readTree(row.get("result").toString())); }
        catch(Exception e) { throw new IllegalStateException(e); }
        row.remove("result"); return row;
    }
    public void failed(String id, String error) {
        jdbc.update("UPDATE order_job SET status='FAILED',error=? WHERE id=? AND status='QUEUED'",error,id);
    }
    public List<Map<String,Object>> selectLockedJob(String id) {
        return jdbc.queryForList("SELECT payload,status FROM order_job WHERE id=? FOR UPDATE",id);
    }
    public void markSucceeded(String id, String resultJson) {
        jdbc.update("UPDATE order_job SET status='SUCCEEDED',result=? WHERE id=?",resultJson,id);
    }
}
