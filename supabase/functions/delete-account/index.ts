import { serve } from "https://deno.land/std@0.224.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

serve(async (req) => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), {
      status: 405,
      headers: { "Content-Type": "application/json" },
    });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const authHeader = req.headers.get("Authorization");

  if (!supabaseUrl || !serviceRoleKey || !authHeader) {
    return new Response(JSON.stringify({ error: "Missing Supabase server config or token" }), {
      status: 500,
      headers: { "Content-Type": "application/json" },
    });
  }

  const adminClient = createClient(supabaseUrl, serviceRoleKey);
  const jwt = authHeader.replace(/^Bearer\s+/i, "").trim();
  const { data: authData, error: authErr } = await adminClient.auth.getUser(jwt);

  if (authErr || !authData.user) {
    return new Response(JSON.stringify({ error: "Invalid or expired session" }), {
      status: 401,
      headers: { "Content-Type": "application/json" },
    });
  }

  const userId = authData.user.id;
  const buckets = ["marketplace-media", "media"];

  for (const bucket of buckets) {
    const { data: userPosts } = await adminClient
      .from("posts")
      .select("media_path")
      .eq("seller_id", userId);

    const paths = (userPosts ?? [])
      .map((r) => r.media_path)
      .filter((p): p is string => typeof p === "string" && p.length > 0);

    if (paths.length > 0) {
      await adminClient.storage.from(bucket).remove(paths);
    }

    for (const prefix of [`posts/${userId}`, `avatars/${userId}`, userId]) {
      const { data: files } = await adminClient.storage.from(bucket).list(prefix);
      if (files && files.length > 0) {
        const fullPaths = files.map((f) => `${prefix}/${f.name}`);
        await adminClient.storage.from(bucket).remove(fullPaths);
      }
    }
  }

  const { error: profileErr } = await adminClient
    .from("profiles")
    .delete()
    .eq("id", userId);

  if (profileErr) {
    return new Response(JSON.stringify({ error: profileErr.message }), {
      status: 500,
      headers: { "Content-Type": "application/json" },
    });
  }

  const { error: deleteUserErr } = await adminClient.auth.admin.deleteUser(userId);
  if (deleteUserErr) {
    return new Response(JSON.stringify({ error: deleteUserErr.message }), {
      status: 500,
      headers: { "Content-Type": "application/json" },
    });
  }

  return new Response(JSON.stringify({ deleted: true }), {
    status: 200,
    headers: { "Content-Type": "application/json" },
  });
});
