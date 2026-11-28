import assert from 'node:assert/strict';import {writeFileSync} from 'node:fs';
const base='http://localhost:8080';
async function api(path,method='GET',body,token){const r=await fetch(base+path,{method,headers:{'Content-Type':'application/json',...(token?{Authorization:`Bearer ${token}`}:{})},...(body?{body:JSON.stringify(body)}:{})});const value=await r.json();assert.ok(r.ok,JSON.stringify(value));return value;}
const admin=await api('/api/auth/login','POST',{username:'admin',password:'admin123'});
const user=await api('/api/auth/login','POST',{username:'coursework',password:'admin123'});
const original=await api('/api/books/1');const proof={checks:[]};
try {
 await api('/api/books/1/stock','PATCH',{stock:original.stock+1},admin.token);
 const changed=await api('/api/books/1');assert.equal(changed.stock,original.stock+1);proof.checks.push('PASS inventory RPC stock update and detail cache invalidation');
 await api('/api/books/1','PUT',{title:original.title+'（快照回归验证）',author:original.author},admin.token);
 const orders=await api('/api/orders?userId='+user.user.id,'GET',undefined,user.token);
 assert.ok(orders.length>0);assert.ok(orders.flatMap(o=>o.items).filter(i=>i.book.id===1).every(i=>i.book.title===original.title));
 proof.checks.push('PASS historical order book title remains unchanged after catalog title edit');
} finally {
 await api('/api/books/1','PUT',{title:original.title,author:original.author,stock:original.stock},admin.token);
}
assert.equal((await api('/api/books/1')).stock,original.stock);
proof.passed=true;writeFileSync(new URL('../docs/coursework/evidence/write-regressions.json',import.meta.url),JSON.stringify(proof,null,2));console.log(proof);
