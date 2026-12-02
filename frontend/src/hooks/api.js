import axios from "axios";
import { API_URL } from "../config";

const api = axios.create({
  baseURL: `${API_URL}/api`,
  withCredentials: true,
});

// Attach token automatically before every request
api.interceptors.request.use((config) => {
  const token = localStorage.getItem("token"); // useAuth stores it here
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

export default api;
