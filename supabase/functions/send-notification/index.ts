import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

Deno.serve(async (req) => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405 });
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    const fcmServerKey = Deno.env.get("FCM_SERVER_KEY") ?? "";
    const resendApiKey = Deno.env.get("RESEND_API_KEY") ?? "";
    const fromEmail = Deno.env.get("RESEND_FROM_EMAIL") ?? "abihaniexpress@gmail.com";

    const adminClient = createClient(supabaseUrl, serviceKey);
    const { recipient_id, title, body, send_email } = await req.json();

    if (!recipient_id || !title || !body) {
      return new Response(JSON.stringify({ error: "Missing recipient_id, title, or body" }), {
        status: 400,
      });
    }

    const { data: profile } = await adminClient
      .from("profiles")
      .select("email, fcm_token")
      .eq("id", recipient_id)
      .single();

    let fcmDelivered = false;
    if (profile?.fcm_token && fcmServerKey) {
      const fcmRes = await fetch("https://fcm.googleapis.com/fcm/send", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `key=${fcmServerKey}`,
        },
        body: JSON.stringify({
          to: profile.fcm_token,
          notification: { title, body },
          data: { recipient_id, title, body },
        }),
      });
      fcmDelivered = fcmRes.ok;
    }

    let emailDelivered = false;
    if (send_email && profile?.email && resendApiKey) {
      const resendRes = await fetch("https://api.resend.com/emails", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${resendApiKey}`,
        },
        body: JSON.stringify({
          from: `Abihani Express <${fromEmail}>`,
          to: [profile.email],
          subject: title,
          html: `<div style="font-family:sans-serif;padding:16px;color:#111;">
            <h2 style="color:#C8102E;margin-top:0;">Abihani Express</h2>
            <p><strong>${title}</strong></p>
            <p>${body}</p>
          </div>`,
        }),
      });
      emailDelivered = resendRes.ok;
    }

    return new Response(
      JSON.stringify({ ok: true, fcmDelivered, emailDelivered }),
      { status: 200, headers: { "Content-Type": "application/json" } },
    );
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), { status: 500 });
  }
});
