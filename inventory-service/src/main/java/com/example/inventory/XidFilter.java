package com.example.inventory;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.apache.seata.core.context.RootContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
@Component
public class XidFilter extends OncePerRequestFilter {
 private final String token;
 public XidFilter(@Value("${coursework.internal-token}") String token) {this.token=token;}
 // 校验内部请求凭证，把请求携带的 XID 绑定到当前线程，结束时解除绑定。
 @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws ServletException,IOException {
  if(!token.equals(req.getHeader("X-Internal-Token"))) {res.sendError(403);return;}
  String xid=req.getHeader(RootContext.KEY_XID);
  boolean read = req.getMethod().equals("GET") ||
      (req.getMethod().equals("POST") && req.getRequestURI().equals("/internal/inventory/batch"));
  if(!read && (xid==null || xid.isBlank())) {res.sendError(400,"Missing XID");return;}
  try {if(xid!=null) RootContext.bind(xid);chain.doFilter(req,res);}
  finally {if(xid!=null) RootContext.unbind();}
 }
}
