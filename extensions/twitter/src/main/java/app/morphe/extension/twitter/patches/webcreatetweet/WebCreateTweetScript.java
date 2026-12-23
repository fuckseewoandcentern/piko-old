/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.webcreatetweet;

/** NeoFreeBird WebXTID.js: asks the x.com web client for x-client-transaction-id. */
final class WebCreateTweetScript {
    private WebCreateTweetScript() {}

    static final String SOURCE =
            "// WebXTID.js — injected into NeoFreeBird's authenticated offscreen x.com webview.\n" +
            "//\n" +
            "// Purpose: get a valid `x-client-transaction-id` for the CreateTweet rewrite (X\n" +
            "// rate-limits requests without one) by reusing the web client's OWN generator, so\n" +
            "// there are no reimplemented algorithm constants to go stale.\n" +
            "//\n" +
            "// The only hardcoded strings here are structural anchors used to LOCATE the client's\n" +
            "// code (the webpack global name and the transaction module's stable feature-flag +\n" +
            "// header strings) — not algorithm secrets.\n" +
            "//\n" +
            "// Exposes on window:\n" +
            "//   __bhtTransactionId(path, method) -> calls the client's own transaction-id\n" +
            "//       generator. `path` is the client-internal form: /graphql/<queryId>/<Operation>.\n" +
            "(function(){\n" +
            " if(window.__bhtTransactionId)return;\n" +
            "\n" +
            " function withTimeout(p,ms){return Promise.race([p,new Promise(function(_,rej){setTimeout(function(){rej(new Error(\"timeout\"));},ms);})]);}\n" +
            "\n" +
            " // Acquire webpack's require via the chunk-array push trick. The chunk array may not\n" +
            " // exist yet when we run (bundles still loading), so we pre-create it: webpack's\n" +
            " // bootstrap does `self[name]=self[name]||[]` then forEach()s existing entries, so our\n" +
            " // pushed entry is processed (and our callback invoked) once the runtime installs.\n" +
            " async function getWreq(){\n" +
            "  if(window.__bhtWreq)return window.__bhtWreq;\n" +
            "  var name=\"webpackChunk_twitter_responsive_web\";\n" +
            "  window[name]=window[name]||[];\n" +
            "  var arr=window[name];\n" +
            "  var req=await new Promise(function(resolve,reject){\n" +
            "   var done=false;\n" +
            "   var finish=function(r){ if(!done){ done=true; resolve(r); } };\n" +
            "   try{ arr.push([[\"__bht_\"+Date.now()],{},finish]); }\n" +
            "   catch(e){ reject(e); return; }\n" +
            "   setTimeout(function(){ if(!done){ done=true; reject(new Error(\"webpack not ready (timeout)\")); } },15000);\n" +
            "  });\n" +
            "  window.__bhtWreq=req;\n" +
            "  return req;\n" +
            " }\n" +
            "\n" +
            " // Find and call the client's transaction-id generator. The transaction module is\n" +
            " // located by a stable source signature (not its per-build numeric id). Rather than\n" +
            " // guess which minified export is the generator, we call EVERY function export with\n" +
            " // (host, path, method) and keep whichever returns a valid token. The winning function\n" +
            " // is cached on window.__bhtGen for subsequent calls.\n" +
            " async function realGen(host,path,method){\n" +
            "  if(window.__bhtGen){ return await window.__bhtGen(host,path,method); }\n" +
            "  var req=await getWreq();\n" +
            "  if(!req||!req.m)throw new Error(\"no req.m\");\n" +
            "  var keys=Object.keys(req.m);\n" +
            "  var cands=[];\n" +
            "  for(var i=0;i<keys.length;i++){\n" +
            "   var src;\n" +
            "   try{src=req.m[keys[i]].toString();}catch(e){continue;}\n" +
            "   if(src.indexOf(\"x-client-transaction-id\")!==-1&&src.indexOf(\"rweb_client_transaction_id_enabled\")!==-1){cands.push(keys[i]);}\n" +
            "  }\n" +
            "  if(cands.length===0)throw new Error(\"txn module not found (\"+keys.length+\" mods)\");\n" +
            "  var lastErr=null;\n" +
            "  for(var c=0;c<cands.length;c++){\n" +
            "   var exp;\n" +
            "   try{exp=req(cands[c]);}catch(e){continue;}\n" +
            "   for(var k in exp){\n" +
            "    var f;\n" +
            "    try{f=exp[k];}catch(e){continue;}\n" +
            "    if(typeof f!==\"function\")continue;\n" +
            "    try{\n" +
            "     var out=await f(host,path,method);\n" +
            "     if(typeof out===\"string\"&&out.length>10){\n" +
            "      var dec=\"\";try{dec=atob(out);}catch(e){}\n" +
            "      if(dec.slice(0,2)!==\"e:\"){ window.__bhtGen=f; return out; }\n" +
            "      lastErr=\"client:\"+dec.slice(0,80);\n" +
            "     }\n" +
            "    }catch(e){}\n" +
            "   }\n" +
            "  }\n" +
            "  throw new Error(lastErr||(\"generator export not found (cands=\"+cands.length+\")\"));\n" +
            " }\n" +
            "\n" +
            " // X's current web client is an ES-module build (Vite) and has no webpack container any\n" +
            " // more. The generator lives in a module whose minified names change on every deploy, so\n" +
            " // it is located by structure: a script that mentions the transaction header + its flag\n" +
            " // and builds the id from `<url>.hostname, <url>.pathname, <method>.toUpperCase()`.\n" +
            " function isToken(t){\n" +
            "  if(typeof t!==\"string\"||t.length<=10)return false;\n" +
            "  var d=\"\";try{d=atob(t);}catch(e){}\n" +
            "  return d.slice(0,2)!==\"e:\";\n" +
            " }\n" +
            " function scriptUrls(){\n" +
            "  var seen={},out=[];\n" +
            "  function add(u){ if(u&&/\\.js(\\?|$)/.test(u)&&!seen[u]){seen[u]=1;out.push(u);} }\n" +
            "  var i;\n" +
            "  try{ var s=document.scripts; for(i=0;i<s.length;i++)add(s[i].src); }catch(e){}\n" +
            "  try{ var l=document.querySelectorAll('link[rel=\"modulepreload\"],link[rel=\"preload\"][as=\"script\"]'); for(i=0;i<l.length;i++)add(l[i].href); }catch(e){}\n" +
            "  try{ var r=performance.getEntriesByType(\"resource\"); for(i=0;i<r.length;i++)add(r[i].name); }catch(e){}\n" +
            "  return out;\n" +
            " }\n" +
            " function looksLikeGenerator(src){\n" +
            "  return src.indexOf(\"x-client-transaction-id\")!==-1 &&\n" +
            "         src.indexOf(\"rweb_client_transaction_id_enabled\")!==-1 &&\n" +
            "         /\\w+\\.hostname,\\w+\\.pathname,\\w+\\.toUpperCase\\(\\)/.test(src);\n" +
            " }\n" +
            " async function findModuleUrl(){\n" +
            "  if(window.__bhtModUrl)return window.__bhtModUrl;\n" +
            "  if(window.__bhtModUrlPromise)return await window.__bhtModUrlPromise;\n" +
            "  window.__bhtModUrlPromise=(async function(){\n" +
            "   var urls=scriptUrls(),next=0,found=null;\n" +
            "   async function worker(){\n" +
            "    while(!found){\n" +
            "     var k=next++; if(k>=urls.length)return;\n" +
            "     try{\n" +
            "      var res=await fetch(urls[k],{credentials:\"omit\"});\n" +
            "      var text=await res.text();\n" +
            "      if(looksLikeGenerator(text)){found=urls[k];return;}\n" +
            "     }catch(e){}\n" +
            "    }\n" +
            "   }\n" +
            "   await Promise.all([worker(),worker(),worker(),worker(),worker(),worker()]);\n" +
            "   if(!found)throw new Error(\"generator module not found (\"+urls.length+\" scripts)\");\n" +
            "   window.__bhtModUrl=found;\n" +
            "   return found;\n" +
            "  })();\n" +
            "  try{ return await window.__bhtModUrlPromise; }\n" +
            "  catch(e){ window.__bhtModUrlPromise=null; throw e; }\n" +
            " }\n" +
            " async function moduleGen(path,method){\n" +
            "  if(window.__bhtModGen)return await window.__bhtModGen(path,method);\n" +
            "  var url=await findModuleUrl();\n" +
            "  var mod=await import(url);\n" +
            "  var fns=[];\n" +
            "  for(var k in mod){\n" +
            "   var f;try{f=mod[k];}catch(e){continue;}\n" +
            "   if(typeof f!==\"function\")continue;\n" +
            "   var s=\"\";try{s=Function.prototype.toString.call(f);}catch(e){continue;}\n" +
            "   if(s.length<600&&s.indexOf(\".hostname\")!==-1&&s.indexOf(\".pathname\")!==-1&&s.indexOf(\"toUpperCase\")!==-1)fns.push(f);\n" +
            "  }\n" +
            "  if(!fns.length)throw new Error(\"no generator export (\"+Object.keys(mod).length+\" exports)\");\n" +
            "  var yes=function(){return true;};\n" +
            "  var shapes=[\n" +
            "   function(f,p,m){return f(new URL(\"https://api.x.com\"+p),m,yes);},\n" +
            "   function(f,p,m){return f(new URL(\"https://x.com\"+p),m,yes);},\n" +
            "   function(f,p,m){return f(\"x.com\",p,m);}\n" +
            "  ];\n" +
            "  var last=null;\n" +
            "  for(var a=0;a<fns.length;a++){\n" +
            "   for(var b=0;b<shapes.length;b++){\n" +
            "    try{\n" +
            "     var out=await shapes[b](fns[a],path,method);\n" +
            "     if(isToken(out)){\n" +
            "      var fn=fns[a],shape=shapes[b];\n" +
            "      window.__bhtModGen=function(p,m){return shape(fn,p,m);};\n" +
            "      return out;\n" +
            "     }\n" +
            "    }catch(e){last=String((e&&e.message)||e).slice(0,80);}\n" +
            "   }\n" +
            "  }\n" +
            "  throw new Error(last||\"generator returned no token\");\n" +
            " }\n" +
            " // Start looking right away so the first post doesn't wait for the search.\n" +
            " setTimeout(function(){ if(!window[\"webpackChunk_twitter_responsive_web\"])findModuleUrl().catch(function(){}); },0);\n" +
            "\n" +
            " window.__bhtTransactionId=async function(path,method){\n" +
            "  var errors=[];\n" +
            "  var attempts=[];\n" +
            "  if(window[\"webpackChunk_twitter_responsive_web\"])attempts.push(function(){return realGen(\"https://x.com\",path,method);});\n" +
            "  attempts.push(function(){return withTimeout(moduleGen(path,method),20000);});\n" +
            "  // The generator sometimes answers with an error token right after the page started\n" +
            "  // (its keys are not loaded yet); a short pause and another try usually fixes that.\n" +
            "  for(var round=0;round<3;round++){\n" +
            "   for(var i=0;i<attempts.length;i++){\n" +
            "    try{\n" +
            "     var t=await attempts[i]();\n" +
            "     if(isToken(t))return t;\n" +
            "     errors.push(\"bad token\");\n" +
            "    }catch(e){\n" +
            "     errors.push(((e&&e.message)?e.message:String(e))||\"unknown\");\n" +
            "    }\n" +
            "   }\n" +
            "   window.__bhtModGen=null;\n" +
            "   await new Promise(function(r){setTimeout(r,1500);});\n" +
            "  }\n" +
            "  return (\"ERR:\"+errors.slice(0,3).join(\" | \")).slice(0,160);\n" +
            " };\n" +
            "})();\n";
}
