import { readFile, mkdir, cp, writeFile, stat } from 'node:fs/promises';
import { dirname, resolve, relative } from 'node:path';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';
const base=resolve(dirname(fileURLToPath(import.meta.url)),'..');
const output=resolve(process.argv[2]||resolve(base,'dist'));
if(output===base||base.startsWith(output+'/'))throw Error('Use a separate output directory');
const html=await readFile(resolve(base,'index.html'),'utf8');
if(!html.includes('reLinkiGram 3.3')||html.includes('serostgram'))throw Error('Outdated release information');
const ids=[...html.matchAll(/\bid="([^"]+)"/g)].map(v=>v[1]);
if(new Set(ids).size!==ids.length)throw Error('Duplicate document ID');
for(const [,value] of html.matchAll(/\b(?:src|href)="([^"]+)"/g)){
  if(value.startsWith('#')){if(!ids.includes(value.slice(1)))throw Error('Missing anchor '+value);}
  else if(!/^(https?:|mailto:|data:)/.test(value))await stat(resolve(base,value.split('?')[0]));
}
const js=spawnSync(process.execPath,['--check',resolve(base,'js/main.js')],{stdio:'inherit'});
if(js.status!==0)throw Error('JavaScript failed syntax check');
await mkdir(output,{recursive:true});
for(const f of ['index.html','css','js','fonts','images','favicon.png','robots.txt','sitemap.xml','.well-known'])await cp(resolve(base,f),resolve(output,f),{recursive:true,force:true});
console.log('Static landing build complete: '+relative(base,output));
