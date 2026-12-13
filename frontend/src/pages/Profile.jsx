import { useEffect, useState } from "react";
import api from "../services/api";
import { useAuth } from "../context/useAuth";
import { useNavigate } from "react-router-dom";

export default function Profile() {
  const { user, refreshUser, logout } = useAuth();
  const navigate = useNavigate();
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({ name: "", email: "", phoneNumber: "" });
  const [password, setPassword] = useState({ currentPassword: "", newPassword: "" });
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    api.get("/users/me").then(({ data }) => {
      if (!active) return;
      setProfile(data);
      setForm({ name: data.name, email: data.email, phoneNumber: data.phoneNumber || "" });
    }).catch((err) => setError(err.response?.data?.message || "Could not load profile"))
      .finally(() => setLoading(false));
    return () => { active = false; };
  }, []);

  const saveProfile = async (event) => {
    event.preventDefault(); setSaving(true); setError(""); setMessage("");
    try {
      const { data } = await api.put("/users/me", form);
      const emailChanged = data.email !== user?.email;
      setProfile(data); setForm({ name: data.name, email: data.email, phoneNumber: data.phoneNumber || "" });
      refreshUser({ name: data.name, email: data.email });
      if (emailChanged) {
        logout();
        navigate("/login", { replace: true, state: { message: "Email updated. Sign in again." } });
      } else setMessage("Profile updated successfully.");
    } catch (err) { setError(err.response?.data?.message || "Could not update profile"); }
    finally { setSaving(false); }
  };

  const changePassword = async (event) => {
    event.preventDefault(); setSaving(true); setError(""); setMessage("");
    try {
      await api.put("/users/me/password", password);
      logout();
      navigate("/login", { replace: true, state: { message: "Password changed. Sign in with your new password." } });
      setPassword({ currentPassword: "", newPassword: "" });
    } catch (err) { setError(err.response?.data?.message || "Could not change password"); }
    finally { setSaving(false); }
  };

  if (loading) return <main className="min-h-screen bg-slate-100 p-6 text-center" role="status">Loading profile…</main>;
  if (!profile) return <main className="min-h-screen bg-slate-100 p-6"><p role="alert">{error}</p></main>;

  return <main className="min-h-screen bg-slate-100 px-4 py-8 sm:px-6">
    <div className="mx-auto max-w-3xl space-y-6">
      <header><h1 className="text-3xl font-bold text-slate-800">Your profile</h1><p className="mt-2 text-slate-500">Manage your contact details and password.</p></header>
      {error && <p role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-red-700">{error}</p>}
      {message && <p role="status" className="rounded-lg border border-green-200 bg-green-50 p-3 text-green-700">{message}</p>}
      <form onSubmit={saveProfile} className="space-y-5 rounded-2xl bg-white p-5 shadow-sm sm:p-8">
        <h2 className="text-xl font-semibold text-slate-800">Contact information</h2>
        <label className="block text-sm font-medium text-slate-700">Full name<input required maxLength={120} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2.5" /></label>
        <label className="block text-sm font-medium text-slate-700">Email<input required type="email" maxLength={255} value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2.5" /></label>
        <label className="block text-sm font-medium text-slate-700">Phone number<input type="tel" maxLength={32} pattern="[+0-9() .-]{7,32}" value={form.phoneNumber} onChange={(e) => setForm({ ...form, phoneNumber: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2.5" /></label>
        <p className="text-sm text-slate-500">Account type: {profile.role} · User #{profile.id}</p>
        <button disabled={saving} className="rounded-lg bg-blue-600 px-5 py-2.5 font-semibold text-white disabled:opacity-50">{saving ? "Saving…" : "Save profile"}</button>
      </form>
      <form onSubmit={changePassword} className="space-y-5 rounded-2xl bg-white p-5 shadow-sm sm:p-8">
        <h2 className="text-xl font-semibold text-slate-800">Change password</h2>
        <label className="block text-sm font-medium text-slate-700">Current password<input required type="password" autoComplete="current-password" value={password.currentPassword} onChange={(e) => setPassword({ ...password, currentPassword: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2.5" /></label>
        <label className="block text-sm font-medium text-slate-700">New password<input required type="password" minLength={12} maxLength={128} autoComplete="new-password" value={password.newPassword} onChange={(e) => setPassword({ ...password, newPassword: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2.5" /><span className="mt-1 block text-xs text-slate-500">Use at least 12 characters.</span></label>
        <button disabled={saving} className="rounded-lg bg-slate-800 px-5 py-2.5 font-semibold text-white disabled:opacity-50">{saving ? "Updating…" : "Change password"}</button>
      </form>
    </div>
  </main>;
}
