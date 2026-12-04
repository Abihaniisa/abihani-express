import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const b64 = pem.replace(/-----BEGIN PRIVATE KEY-----/g,"").replace(/-----END PRIVATE KEY-----/g,"").replace(/\s+/g,"");
  const bin = atob(b64); const bytes = new Uint8Array(bin.length);
  for (let i=0;i<bin.length;i++) bytes[i]=bin.charCodeAt(i);
  return bytes.buffer;
}
function b64url(x: Uint8Array|string): string {
  const b = typeof x === "string" ? new TextEncoder().encode(x) : x;
  let s=""; for(let i=0;i<b.length;i++) s+=String.fromCharCode(b[i]);
  return btoa(s).replace(/\+/g,"-").replace(/\//g,"_").replace(/=+$/,"");
}
async function fcmToken(saJson: string): Promise<string> {
  const sa = JSON.parse(saJson); const now = Math.floor(Date.now()/1000);
  const h = b64url(JSON.stringify({alg:"RS256",typ:"JWT"}));
  const c = b64url(JSON.stringify({iss:sa.client_email,scope:"https://www.googleapis.com/auth/firebase.messaging",aud:"https://oauth2.googleapis.com/token",iat:now,exp:now+3600}));
  const input = `${h}.${c}`;
  const key = await crypto.subtle.importKey("pkcs8", pemToArrayBuffer(sa.private_key), {name:"RSASSA-PKCS1-v1_5",hash:"SHA-256"}, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(input)));
  const jwt = `${input}.${b64url(sig)}`;
  const res = await fetch("https://oauth2.googleapis.com/token", {method:"POST",headers:{"Content-Type":"application/x-www-form-urlencoded"},body:new URLSearchParams({grant_type:"urn:ietf:params:oauth:grant-type:jwt-bearer",assertion:jwt})});
  return (await res.json()).access_token ?? "";
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", {headers:corsHeaders});
  try {
    const { notification_id } = await req.json();
    if (!notification_id) return new Response(JSON.stringify({error:"notification_id required"}), {status:400,headers:{...corsHeaders,"Content-Type":"application/json"}});

    const supabase = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
    const { data: n } = await supabase.from("notifications").select("recipient_id, title, body, type, post_id, actor_id").eq("id", notification_id).single();
    if (!n) return new Response(JSON.stringify({ok:false,reason:"not_found"}), {headers:{...corsHeaders,"Content-Type":"application/json"}});

    const { data: p } = await supabase.from("profiles").select("fcm_token").eq("id", n.recipient_id).single();
    if (!p?.fcm_token) return new Response(JSON.stringify({ok:false,reason:"no_token"}), {headers:{...corsHeaders,"Content-Type":"application/json"}});

    const saJson = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON") ?? "";
    const projectId = Deno.env.get("FIREBASE_PROJECT_ID") ?? "abihani-express-application";
    if (!saJson) return new Response(JSON.stringify({ok:false,reason:"no_sa"}), {headers:{...corsHeaders,"Content-Type":"application/json"}});

    const token = await fcmToken(saJson);
    if (!token) return new Response(JSON.stringify({ok:false,reason:"no_fcm_token"}), {headers:{...corsHeaders,"Content-Type":"application/json"}});

    const r = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
      method:"POST",
      headers:{"Authorization":`Bearer ${token}`,"Content-Type":"application/json"},
      body: JSON.stringify({ message: { token: p.fcm_token,
        data: { title: n.title, body: n.body,
                notification_id: String(notification_id), type: n.type ?? "",
                post_id: n.post_id ?? "", actor_id: n.actor_id ?? "" }
      }})
    });
    const ok = r.ok;
    return new Response(JSON.stringify({ok, status:r.status}), {headers:{...corsHeaders,"Content-Type":"application/json"}});
  } catch (err) {
    return new Response(JSON.stringify({error:String(err)}), {status:500,headers:{...corsHeaders,"Content-Type":"application/json"}});
  }
});
