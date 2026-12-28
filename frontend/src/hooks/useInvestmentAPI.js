// src/hooks/useInvestmentAPI.js
import { useState, useEffect, useCallback } from 'react';
import api from '../hooks/api';
import { useAuth } from '../auth/AuthContext';

export const useInvestmentAPI = () => {
    const [investments, setInvestments] = useState([]);
    const [trades, setTrades] = useState([]);
    const [summary, setSummary] = useState(null);
    const [balance, setBalance] = useState(0);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState(null);
    const { getToken } = useAuth(); // still used for login state checking

    // reloads everything a buy or sell can change
    const refresh = useCallback(async () => {
        const [investmentsRes, tradesRes, summaryRes, balanceRes] = await Promise.all([
            api.get('/investments'),
            api.get('/investments/trades'),
            api.get('/investments/summary'),
            api.get('/transactions/balance'),
        ]);
        setInvestments(investmentsRes.data);
        setTrades(tradesRes.data);
        setSummary(summaryRes.data);
        setBalance(balanceRes.data);
    }, []);

    const fetchInvestments = useCallback(async () => {
        setLoading(true);
        setError(null);

        try {
            const token = getToken();
            if (!token) {
                setError("Not authenticated. Please login first.");
                setLoading(false);
                return;
            }

            await refresh();
        } catch (err) {
            console.error('Error fetching investments:', err);
            if (err.response?.status === 403) {
                setError("Access denied. Please login again.");
            } else {
                setError("Failed to load investment portfolio. Check backend server and CORS.");
            }
        } finally {
            setLoading(false);
        }
    }, [getToken, refresh]);

    // buy and sell return { ok, message } so the page can show the reason without losing the form
    const runTrade = async (request) => {
        if (!getToken()) {
            return { ok: false, message: "Not authenticated. Please login first." };
        }
        try {
            await request();
            await refresh();
            return { ok: true };
        } catch (err) {
            console.error('Trade failed:', err);
            return { ok: false, message: err.response?.data?.message || err.message };
        }
    };

    const addInvestment = (investmentData) =>
        runTrade(() => api.post('/investments', investmentData));

    const sellInvestment = (symbol, shares) =>
        runTrade(() => api.post('/investments/sell', { symbol, shares }));

    useEffect(() => {
        fetchInvestments();
    }, [fetchInvestments]);

    return {
        investments,
        trades,
        summary,
        balance,
        loading,
        error,
        addInvestment,
        sellInvestment,
    };
};
