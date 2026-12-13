import { useState } from "react";
import api from "../services/api";
import { AuthContext } from "./AuthContext.js";

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    const storedUser = localStorage.getItem("user");
    if (storedUser) {
      try {
        return JSON.parse(storedUser);
      } catch {
        localStorage.removeItem("user");
      }
    }
    return null;
  });
  const loading = false;

  const login = async (email, password) => {
    const response = await api.post("/users/login", {
      email,
      password,
    });

    const { token, userId, name, email: userEmail, role } = response.data;

    const loggedInUser = {
      id: userId,
      name,
      email: userEmail,
      role,
    };

    localStorage.setItem("token", token);
    localStorage.setItem("user", JSON.stringify(loggedInUser));

    setUser(loggedInUser);

    return response.data;
  };
  const register = async (data) => {
    const response = await api.post("/users", data);
    return response.data;
  };

  const logout = () => {
    localStorage.removeItem("token");
    localStorage.removeItem("user");
    setUser(null);
  };

  const refreshUser = (updatedUser) => {
    const next = { ...user, ...updatedUser };
    localStorage.setItem("user", JSON.stringify(next));
    setUser(next);
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        loading,
        login,
        register,
        logout,
        refreshUser,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}
