import React, { createContext, useState, useEffect, useContext } from 'react';
import axios from 'axios';

const AuthContext = createContext(null);

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(null);
  const [token, setToken] = useState(null);
  const [loading, setLoading] = useState(true);

  // Initialize state from localstorage
  useEffect(() => {
    const storedUser = localStorage.getItem('gitinsight_user');
    const storedToken = localStorage.getItem('gitinsight_token');

    if (storedUser && storedToken) {
      setUser(JSON.parse(storedUser));
      setToken(storedToken);
      // Set axios default auth header
      axios.defaults.headers.common['Authorization'] = `Bearer ${storedToken}`;
    }
    setLoading(false);
  }, []);

  // Axios Interceptors for JWT & 401 Handling
  useEffect(() => {
    if (token) {
      axios.defaults.headers.common['Authorization'] = `Bearer ${token}`;
    } else {
      delete axios.defaults.headers.common['Authorization'];
    }

    const interceptor = axios.interceptors.response.use(
      (response) => response,
      (error) => {
        if (error.response && error.response.status === 401) {
          logout();
        }
        return Promise.reject(error);
      }
    );

    return () => {
      axios.interceptors.response.eject(interceptor);
    };
  }, [token]);

  const login = async (username, password) => {
    try {
      const response = await axios.post('/api/auth/login', { username, password });
      const { token: jwtToken, username: name, email, role } = response.data;
      
      const userData = { username: name, email, role };
      
      localStorage.setItem('gitinsight_user', JSON.stringify(userData));
      localStorage.setItem('gitinsight_token', jwtToken);
      
      setUser(userData);
      setToken(jwtToken);
      return { success: true };
    } catch (error) {
      return {
        success: false,
        message: error.response?.data?.message || error.response?.data || 'Login failed. Please check credentials.'
      };
    }
  };

  const register = async (username, email, password) => {
    try {
      const response = await axios.post('/api/auth/register', { username, email, password });
      const { token: jwtToken, username: name, email: userEmail, role } = response.data;
      
      const userData = { username: name, email: userEmail, role };
      
      localStorage.setItem('gitinsight_user', JSON.stringify(userData));
      localStorage.setItem('gitinsight_token', jwtToken);
      
      setUser(userData);
      setToken(jwtToken);
      return { success: true };
    } catch (error) {
      return {
        success: false,
        message: error.response?.data || 'Registration failed. Try again.'
      };
    }
  };

  const logout = () => {
    localStorage.removeItem('gitinsight_user');
    localStorage.removeItem('gitinsight_token');
    setUser(null);
    setToken(null);
    delete axios.defaults.headers.common['Authorization'];
  };

  return (
    <AuthContext.Provider value={{ user, token, loading, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => useContext(AuthContext);
