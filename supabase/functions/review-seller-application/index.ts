import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    const resendApiKey = Deno.env.get("RESEND_API_KEY") ?? "";
    const fromEmail = Deno.env.get("RESEND_FROM_EMAIL") ?? "no-reply@mail.abihaniexpress.com.ng";
    const fromName = Deno.env.get("RESEND_FROM_NAME") ?? "Abihani Express";

    const authHeader = req.headers.get("Authorization") ?? "";
    const adminClient = createClient(supabaseUrl, serviceKey);

    const token = authHeader.replace("Bearer ", "").trim();
    const { data: callerData, error: callerErr } = await adminClient.auth.getUser(token);
    if (callerErr || !callerData.user) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const { data: callerProfile } = await adminClient
      .from("profiles")
      .select("id, role, email")
      .eq("id", callerData.user.id)
      .single();

    if (!callerProfile || callerProfile.role !== "admin") {
      return new Response(JSON.stringify({ error: "Admin privileges required" }), {
        status: 403,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const { application_id, decision, admin_note } = await req.json();
    if (!application_id || !["approved", "rejected"].includes(decision)) {
      return new Response(JSON.stringify({ error: "Invalid application_id or decision" }), {
        status: 400,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const { data: appRow, error: appErr } = await adminClient
      .from("seller_applications")
      .select("id, user_id, business_name, whatsapp_number")
      .eq("id", application_id)
      .single();

    if (appErr || !appRow) {
      return new Response(JSON.stringify({ error: "Application not found" }), {
        status: 404,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    await adminClient
      .from("seller_applications")
      .update({
        status: decision,
        admin_note: admin_note ?? null,
        reviewed_by: callerProfile.id,
        reviewed_at: new Date().toISOString(),
      })
      .eq("id", application_id);

    if (decision === "approved") {
      await adminClient
        .from("profiles")
        .update({
          role: "seller",
          is_verified_seller: true,
          whatsapp_number: appRow.whatsapp_number,
          updated_at: new Date().toISOString(),
        })
        .eq("id", appRow.user_id);
    }

    const { data: targetProfile } = await adminClient
      .from("profiles")
      .select("email, display_name")
      .eq("id", appRow.user_id)
      .single();

    const title = decision === "approved"
      ? "Seller Application Approved"
      : "Seller Application Update";
    const bodyText = decision === "approved"
      ? `Your seller application for ${appRow.business_name} has been approved on Abihani Express.`
      : `Your seller application for ${appRow.business_name} was not approved.${admin_note ? ` Note: ${admin_note}` : ""}`;

    await adminClient.from("notifications").insert({
      recipient_id: appRow.user_id,
      title,
      body: bodyText,
      channel: "in_app",
    });

    if (resendApiKey && targetProfile?.email) {
      await fetch("https://api.resend.com/emails", {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${resendApiKey}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          from: `${fromName} <${fromEmail}>`,
          to: [targetProfile.email],
          subject: `${title} - ${fromName}`,
          text: bodyText,
        }),
      });
    }

    return new Response(JSON.stringify({ ok: true, status: decision }), {
      status: 200,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), {
      status: 500,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
