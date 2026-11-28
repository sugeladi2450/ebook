import assert from 'node:assert/strict';
import {execFileSync} from 'node:child_process';
import {writeFileSync,mkdirSync,readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import path from 'node:path';
import {verifyAssignment8Plan} from './lib/assignment8-plan.mjs';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const out=path.join(root,'docs','coursework','evidence');mkdirSync(out,{recursive:true});
const base=process.env.COURSE_API_URL||'http://localhost:8088';
const direct='http://localhost:8080';
const report={runAt:new Date().toISOString(),api:base,checks:[],requests:[]};
const pause=ms=>new Promise(r=>setTimeout(r,ms));
function sql(query){return execFileSync('docker',['exec','-i','ebook-coursework-mysql-1','mysql','-uroot','-pcoursework123','--batch','--raw','--skip-column-names'],{input:query,encoding:'utf8',stdio:['pipe','pipe','ignore']}).trim();}
function redis(...args){return execFileSync('docker',['exec','ebook-coursework-redis-1','redis-cli','--raw',...args],{encoding:'utf8'}).trim();}
function snapshot(){return JSON.parse(sql(`SELECT JSON_OBJECT('stock',(SELECT stock FROM ebook_inventory.inventory WHERE book_id=1),'orders',(SELECT COUNT(*) FROM ebook_orders.order_tbl WHERE user_id=${userId}),'items',(SELECT COUNT(*) FROM ebook_orders.order_item),'nicknameSnapshots',(SELECT COUNT(*) FROM ebook_orders.order_tbl WHERE user_nickname IS NOT NULL),'titleSnapshots',(SELECT COUNT(*) FROM ebook_orders.order_item WHERE book_title IS NOT NULL));`));}
let token,userId;
async function req(route,body,auth=token,url=base){
 const start=performance.now();const res=await fetch(url+route,{method:body?'POST':'GET',headers:{'Content-Type':'application/json',...(auth?{Authorization:`Bearer ${auth}`}:{})},...(body?{body:JSON.stringify(body)}:{})});
 const text=await res.text();let json;try{json=JSON.parse(text);}catch{json=text;}
 return {status:res.status,elapsedMs:Math.round(performance.now()-start),body:json};
}
async function stream(id){
 const start=performance.now();const res=await fetch(base+`/api/orders/${id}/stream`,{headers:{Authorization:`Bearer ${token}`},signal:AbortSignal.timeout(45000)});
 assert.equal(res.status,200);const reader=res.body.getReader(),decoder=new TextDecoder();let text='';
 for(;;){let {value,done}=await reader.read();if(done)break;text+=decoder.decode(value,{stream:true});}
 const frames=text.replace(/\r/g,'').split('\n\n').filter(Boolean);
 const results=frames.map(frame=>frame.split('\n').filter(x=>x.startsWith('data:')).map(x=>x.slice(5).trim()).join('\n')).filter(Boolean).map(JSON.parse);
 const result=results.find(x=>x.status==='SUCCEEDED'||x.status==='FAILED');assert.ok(result,`No terminal SSE: ${text}`);
 return {httpStatus:res.status,elapsedMs:Math.round(performance.now()-start),contentType:res.headers.get('content-type'),raw:text,result};
}
try{
 const login=await req('/api/auth/login',{username:'coursework',password:'admin123'},null);assert.equal(login.status,200,JSON.stringify(login));token=login.body.token;userId=login.body.user.id;
 report.userId=userId;
 const addressId=Number(sql(`SELECT id FROM ebook_orders.shipping_address WHERE user_id=${userId} LIMIT 1;`));
 sql(`INSERT INTO ebook_orders.cart_item(user_id,book_id,number) VALUES(${userId},1,2) ON DUPLICATE KEY UPDATE number=2;`);
 const cartId=Number(sql(`SELECT id FROM ebook_orders.cart_item WHERE user_id=${userId} AND book_id=1;`));
 report.success={before:snapshot()};
 const checkout={userId,shippingAddressId:addressId,cartItemIds:[cartId]};
 report.success.request={method:'POST',url:base+'/api/orders',json:checkout};
 report.success.accepted=await req('/api/orders',checkout);assert.equal(report.success.accepted.status,202,JSON.stringify(report.success.accepted));
 report.success.sse=await stream(report.success.accepted.body.id);assert.equal(report.success.sse.result.status,'SUCCEEDED',JSON.stringify(report.success.sse));
 report.success.after=snapshot();assert.equal(report.success.after.stock,report.success.before.stock-2);assert.equal(report.success.after.orders,report.success.before.orders+1);
 report.checks.push('PASS Kafka POST /api/orders 202 + SseEmitter SUCCEEDED + stock -2 + order +1');
 report.replay=await stream(report.success.accepted.body.id);assert.equal(report.replay.result.status,'SUCCEEDED');
 report.checks.push('PASS terminal SSE replay after completion');
 const beforeDuplicate=snapshot();
 const queueId=report.success.accepted.body.id;
 const payload=sql(`SELECT payload FROM ebook_orders.order_job WHERE id='${queueId}';`);
 execFileSync('docker',['exec','-i','ebook-coursework-kafka-1','/opt/kafka/bin/kafka-console-producer.sh','--bootstrap-server','localhost:9092','--topic','order-events'],{input:payload+'\n',encoding:'utf8',timeout:15000});
 await pause(1500);assert.deepEqual(snapshot(),beforeDuplicate);report.checks.push('PASS duplicate Kafka delivery creates no second order or deduction');
 // 记录异常前状态，确认故障处理后库存、订单和明细的状态恢复。
 report.failure={before:snapshot()};
 const directBody={userId,shippingAddressId:addressId,bookId:1,number:3};
 report.failure.request={method:'POST',url:base+'/api/orders/direct?simulateFailure=true',json:directBody};
 report.failure.accepted=await req('/api/orders/direct?simulateFailure=true',directBody);assert.equal(report.failure.accepted.status,202);
 report.failure.sse=await stream(report.failure.accepted.body.id);assert.equal(report.failure.sse.result.status,'FAILED');
 for(let i=0;i<30&&snapshot().stock!==report.failure.before.stock;i++)await pause(200);
 report.failure.after=snapshot();assert.deepEqual(report.failure.after,report.failure.before);
 report.checks.push('PASS RuntimeException after inventory RPC and order INSERT automatically rolls back both databases');
 report.security={unauthenticated:await req(`/api/orders/${queueId}/status`,null,null)};assert.equal(report.security.unauthenticated.status,401);
 const admin=await req('/api/auth/login',{username:'admin',password:'admin123'},null);assert.equal(admin.status,200);
 report.security.otherUser=await req(`/api/orders/${queueId}/status`,null,admin.body.token);assert.equal(report.security.otherUser.status,403);
 report.checks.push('PASS status/SSE authorization: 401 without JWT, 403 for another user');
 // Direct backend requests isolate caching from the gateway rate limit.
 // 绕过网关验证缓存重建，比较并发请求前后的业务回源计数。
 redis('INCR','book:version');const before=Number(redis('GET','book:metrics:dbLoads')||0);
 const details=await Promise.all(Array.from({length:25},()=>req('/api/books/1',null,null,direct)));assert.ok(details.every(x=>x.status===200));
 const after=Number(redis('GET','book:metrics:dbLoads'));assert.equal(after-before,1);
 const beforeNull=after;const missing=await Promise.all(Array.from({length:15},()=>req('/api/books/999999999',null,null,direct)));assert.ok(missing.every(x=>x.status===404));
 const afterNull=Number(redis('GET','book:metrics:dbLoads'));assert.equal(afterNull-beforeNull,1);
 const version=redis('GET','book:version');
 report.cache={parallelDetailRequests:25,databaseLoads:after-before,parallelMissingRequests:15,missingDatabaseLoads:afterNull-beforeNull,
 detailTtl:Number(redis('TTL',`book:detail:${version}:1`)),nullTtl:Number(redis('TTL',`book:detail:${version}:999999999`)),nullValue:redis('GET',`book:detail:${version}:999999999`)};
 report.checks.push('PASS Redis cache: 25 concurrent misses -> 1 database load; 15 missing IDs -> 1 load and null cache');
 await pause(1500);
 // 对网关并发请求并统计响应，确认至少有一次触发 HTTP 429。
 const start=performance.now();const responses=await Promise.all(Array.from({length:30},(_,i)=>req('/api/books/1',null,null).then(x=>({request:i+1,status:x.status,elapsedMs:x.elapsedMs}))));
 report.rateLimit={tool:'Node.js fetch + Promise.all, 30 simultaneous requests',url:base+'/api/books/1',durationMs:Math.round(performance.now()-start),responses,counts:responses.reduce((a,x)=>(a[x.status]=(a[x.status]||0)+1,a),{})};
 assert.ok(report.rateLimit.counts[429]>0);assert.ok(responses.every(x=>[200,429].includes(x.status)));
 report.checks.push('PASS Spring Cloud Gateway global token bucket 5 req/s produces HTTP 429 under 30-way load');
 // 读取 MySQL 执行计划，校验数据总数及 ICP、覆盖索引和全表扫描对照。
 report.explain=sql(readFileSync(path.join(root,'scripts/sql/explain-assignment8.sql'),'utf8'));
 report.indexPlans=verifyAssignment8Plan(report.explain,sql('SELECT COUNT(*) FROM ebook_index_lab.book;'));
 report.checks.push('PASS MySQL 100000 rows + composite index range scan + ICP + covering index');
 for(const name of ['orders','inventory']){
 const log=readFileSync(path.join(root,'.coursework-runtime',name+'.log'),'utf8');
 report[name+'Log']=log.split('\n').filter(line=>/ORDER_SAVED|ORDER_FAILED|SIMULATED|INVENTORY_DEDUCT|Rollbacked|rollback|committed|Begin new global transaction/.test(line)).slice(-40).join('\n');
 }
 report.passed=true;
}catch(error){report.passed=false;report.error=error.stack;process.exitCode=1;}
writeFileSync(path.join(out,'verification.json'),JSON.stringify(report,null,2));
writeFileSync(path.join(out,'verification.txt'),report.checks.join('\n')+'\n'+(report.error||'ALL CHECKS PASSED')+'\n');
console.log(JSON.stringify({passed:report.passed,checks:report.checks,error:report.error},null,2));
