import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

Deno.serve(async (req) => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), {
      status: 405,
      headers: { "Content-Type": "application/json" },
    });
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    const authHeader = req.headers.get("Authorization") ?? "";

    const userClient = createClient(supabaseUrl, Deno.env.get("SUPABASE_ANON_KEY") ?? "", {
      global: { headers: { Authorization: authHeader } },
    });
    const adminClient = createClient(supabaseUrl, serviceKey);

    const { data: authData, error: authErr } = await userClient.auth.getUser();
    if (authErr || !authData.user) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), { status: 401 });
    }

    const callerId = authData.user.id;
    const { data: callerProfile } = await adminClient
      .from("profiles")
      .select("email, is_admin, is_suspended")
      .eq("id", callerId)
      .single();

    const isAdmin =
      callerProfile &&
      !callerProfile.is_suspended &&
      (callerProfile.is_admin === true ||
        (callerProfile.email ?? "").toLowerCase() === "abihaniexpress@gmail.com");

    if (!isAdmin) {
      return new Response(JSON.stringify({ error: "Forbidden: Admin privileges required" }), {
        status: 403,
      });
    }

    const { application_id, decision, reviewer_notes } = await req.json();
    if (!application_id || !["approved", "rejected"].includes(decision)) {
      return new Response(JSON.stringify({ error: "Invalid application_id or decision" }), {
        status: 400,
      });
    }

    const { data: appRow, error: appErr } = await adminClient
      .from("seller_applications")
      .select("*")
      .eq("id", application_id)
      .single();

    if (appErr || !appRow) {
      return new Response(JSON.stringify({ error: "Seller application not found" }), {
        status: 404,
      });
    }

    const nowIso = new Date().toISOString();
    await adminClient
      .from("seller_applications")
      .update({
        status: decision,
        reviewer_notes: reviewer_notes ?? null,
        reviewed_by: callerId,
        reviewed_at: nowIso,
        updated_at: nowIso,
      })
      .eq("id", application_id);

    const approved = decision === "approved";
    await adminClient
      .from("profiles")
      .update({
        is_seller_approved: approved,
        whatsapp_number: approved ? appRow.whatsapp_number : undefined,
        updated_at: nowIso,
      })
      .eq("id", appRow.user_id);

    await adminClient.from("notifications").insert({
      recipient_id: appRow.user_id,
      actor_id: callerId,
      notif_type: "seller_application",
      title: approved ? "Seller Application Approved!" : "Seller Application Update",
      body: approved
        ? `Your seller account for "${appRow.business_name}" is approved. Official Buy on WhatsApp is now active.`
        : `Your seller application for "${appRow.business_name}" was not approved. ${reviewer_notes ?? ""}`.trim(),
      target_user_id: appRow.user_id,
    });

    return new Response(
      JSON.stringify({ ok: true, application_id, decision, user_id: appRow.user_id }),
      { status: 200, headers: { "Content-Type": "application/json" } },
    );
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), {
      status: 500,
      headers: { "Content-Type": "application/json" },
    });
  }
});
