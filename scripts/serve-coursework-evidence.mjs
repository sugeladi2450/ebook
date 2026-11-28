import http from 'node:http';import fs from 'node:fs';import path from 'node:path';import {fileURLToPath} from 'node:url';
const dir=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'../docs/coursework/evidence');
http.createServer((req,res)=>{
 const name=decodeURIComponent(new URL(req.url,'http://localhost').pathname).slice(1)||'assignment5.html';
 if(name!==path.basename(name)||! /\.(html|json|txt|png|log)$/.test(name)){res.writeHead(404).end();return;}
 try{const data=fs.readFileSync(path.join(dir,name));res.writeHead(200,{'Content-Type':name.endsWith('.html')?'text/html; charset=utf-8':name.endsWith('.png')?'image/png':'text/plain; charset=utf-8'});res.end(data);}catch{res.writeHead(404).end();}
}).listen(8099,'127.0.0.1',()=>console.log('Evidence preview: http://127.0.0.1:8099/assignment5.html'));
