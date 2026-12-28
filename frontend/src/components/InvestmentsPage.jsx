import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useInvestmentAPI } from '../hooks/useInvestmentAPI';
import PortfolioHistoryChart from './PortfolioHistoryChart';

export default function InvestmentsPage() {
    const navigate = useNavigate();
    const { investments, trades, summary, balance, loading, error, addInvestment, sellInvestment } = useInvestmentAPI();
    // feedback from the last buy/sell, shown above the forms
    const [message, setMessage] = useState(null);

    const [newInvestment, setNewInvestment] = useState({
        symbol: '',
        shares: '',
        type: 'Stock',
    });

    const [sale, setSale] = useState({ symbol: '', shares: '' });

    // total shares owned per symbol, since several purchases of the same stock show as separate rows
    const holdings = investments.reduce((acc, inv) => {
        acc[inv.symbol] = (acc[inv.symbol] || 0) + inv.shares;
        return acc;
    }, {});

    const handleSaleChange = (e) => {
        const { name, value } = e.target;
        setSale({ ...sale, [name]: value });
    };

    const handleSellSubmit = async (e) => {
        e.preventDefault();
        const shares = parseFloat(sale.shares);
        if (!sale.symbol || !shares) return;

        const result = await sellInvestment(sale.symbol, shares);
        if (result.ok) {
            setSale({ symbol: '', shares: '' });
            setMessage({ ok: true, text: `Sold ${shares} ${sale.symbol}, the money is back in your balance` });
        } else {
            setMessage({ ok: false, text: result.message });
        }
    };

    const formatCurrency = (amount) => {
        if (amount === null || amount === undefined) return '£0.00';
        const sign = amount < 0 ? '-' : '';
        return `${sign}£${Math.abs(amount).toFixed(2)}`;
    };

    const profitClass = (amount) => (amount || 0) >= 0 ? 'text-[#90ee90]' : 'text-[#ff6347]';
    const formatProfit = (amount) => `${(amount || 0) > 0 ? '+' : ''}${formatCurrency(amount || 0)}`;

    const handleInputChange = (e) => {
        const { name, value } = e.target;
        setNewInvestment({ ...newInvestment, [name]: value });
    };

    const handleFormSubmit = async (e) => {
        e.preventDefault();

        if (!newInvestment.symbol || !newInvestment.shares) {
            alert("Please enter a stock symbol and number of shares.");
            return;
        }

        const shares = parseFloat(newInvestment.shares);

        // 🧠 Backend now handles fetching the live market price
        const payload = {
            symbol: newInvestment.symbol,
            shares: shares,
            type: newInvestment.type
        };

        const result = await addInvestment(payload);

        if (result.ok) {
            setNewInvestment({ symbol: '', shares: '', type: 'Stock' });
            setMessage({ ok: true, text: `Bought ${shares} ${payload.symbol.toUpperCase()} at the live market price` });
        } else {
            setMessage({ ok: false, text: result.message });
        }
    };

    if (loading) {
        return (
            <div className="min-h-screen bg-[#0a0f2c] text-white flex items-center justify-center text-4xl font-silk">
                📈 FETCHING PORTFOLIO DATA...
            </div>
        );
    }

    if (error) {
        return (
            <div className="min-h-screen bg-[#0a0f2c] text-[#ff6347] flex items-center justify-center text-3xl font-bold p-10 text-center nes-container is-dark">
                ⚠️ {error}
            </div>
        );
    }

    return (
        <div className="min-h-screen bg-[#0a0f2c] text-white p-8 flex flex-col items-center">
            <div className="w-full max-w-4xl flex justify-start mb-6">
                <button
                    className="nes-btn is-dark"
                    onClick={() => navigate("/dashboard/finances")}
                >
                    &lt; Back to Finances
                </button>
            </div>

            <h1 className="text-4xl font-silk text-[#FFF9DB] tracking-wider mb-8 text-center">
                Investment Portfolio Manager
            </h1>

            <div className="max-w-4xl w-full nes-container is-dark with-title mb-8 text-center">
                <p className="title text-xl text-[#FFF9DB]">Total Available Funds</p>
                <p className={`text-4xl font-bold ${balance >= 0 ? 'text-[#90ee90]' : 'text-[#ff6347]'}`}>
                    {formatCurrency(balance)}
                </p>
                <p className="text-sm text-gray-400 mt-2">Only money you've saved can be invested</p>
            </div>

            {summary && investments.length + trades.length > 0 && (
                <div className="max-w-4xl w-full nes-container is-dark with-title mb-8">
                    <p className="title text-xl text-[#FFF9DB]">Portfolio Summary</p>
                    <div className="grid grid-cols-1 md:grid-cols-3 gap-4 text-center">
                        <div>
                            <p className="text-sm text-gray-400">Worth now</p>
                            <p className="text-2xl font-bold">{formatCurrency(summary.totalMarketValue)}</p>
                        </div>
                        <div>
                            <p className="text-sm text-gray-400">Unrealised P/L</p>
                            <p className={`text-2xl font-bold ${profitClass(summary.unrealisedProfitLoss)}`}>
                                {formatProfit(summary.unrealisedProfitLoss)}
                            </p>
                            <p className="text-xs text-gray-500">if you sold everything today</p>
                        </div>
                        <div>
                            <p className="text-sm text-gray-400">Realised P/L</p>
                            <p className={`text-2xl font-bold ${profitClass(summary.realisedProfitLoss)}`}>
                                {formatProfit(summary.realisedProfitLoss)}
                            </p>
                            <p className="text-xs text-gray-500">locked in from sales</p>
                        </div>
                    </div>
                </div>
            )}

            {trades.length > 0 && (
                <div className="max-w-4xl w-full nes-container is-dark with-title mb-8">
                    <p className="title text-xl text-[#FFF9DB]">Portfolio Over Time</p>
                    <PortfolioHistoryChart refreshKey={trades.length} />
                </div>
            )}

            {message && (
                <div className={`max-w-4xl w-full nes-container is-dark mb-8 text-center ${message.ok ? 'text-[#90ee90]' : 'text-[#ff6347]'}`}>
                    {message.text}
                </div>
            )}

            {/* A: Add New Investment Form */}
            <div className="max-w-4xl w-full nes-container is-dark with-title mb-10">
                <p className="title text-xl text-[#FFF9DB]">Initiate New Investment</p>
                <form onSubmit={handleFormSubmit}>
                    <div className="nes-field mb-4">
                        <label htmlFor="symbol_field">Stock Symbol</label>
                        <input
                            type="text"
                            id="symbol_field"
                            name="symbol"
                            className="nes-input is-dark text-white"
                            value={newInvestment.symbol}
                            onChange={handleInputChange}
                            placeholder="e.g. TSLA, AAPL"
                            required
                        />
                    </div>

                    <div className="nes-field mb-4">
                        <label htmlFor="shares_field">Number of Shares</label>
                        <input
                            type="number"
                            id="shares_field"
                            name="shares"
                            className="nes-input is-dark text-white"
                            value={newInvestment.shares}
                            onChange={handleInputChange}
                            placeholder="10.0"
                            step="0.01"
                            min="0.01"
                            required
                        />
                    </div>

                    <div className="nes-field mb-6">
                        <label htmlFor="type_select">Type</label>
                        <div className="nes-select">
                            <select
                                id="type_select"
                                name="type"
                                className="w-full bg-[#0a0f2c] text-white border-2 border-white cursor-pointer"
                                value={newInvestment.type}
                                onChange={handleInputChange}
                            >
                                <option value="Stock">Stock</option>
                                <option value="Crypto">Crypto</option>
                                <option value="Mutual Fund">Mutual Fund</option>
                                <option value="Real Estate">Real Estate</option>
                                <option value="Other">Other</option>
                            </select>
                        </div>
                    </div>

                    <button type="submit" className="nes-btn is-success w-full text-xl">
                        LOG INVESTMENT
                    </button>
                </form>
            </div>

            {/* Sell Shares Form */}
            {Object.keys(holdings).length > 0 && (
                <div className="max-w-4xl w-full nes-container is-dark with-title mb-10">
                    <p className="title text-xl text-[#FFF9DB]">Sell Shares</p>
                    <form onSubmit={handleSellSubmit}>
                        <div className="nes-field mb-4">
                            <label htmlFor="sell_symbol_select">Stock</label>
                            <div className="nes-select">
                                <select
                                    id="sell_symbol_select"
                                    name="symbol"
                                    className="w-full bg-[#0a0f2c] text-white border-2 border-white cursor-pointer"
                                    value={sale.symbol}
                                    onChange={handleSaleChange}
                                    required
                                >
                                    <option value="">Choose a holding</option>
                                    {Object.entries(holdings).map(([symbol, shares]) => (
                                        <option key={symbol} value={symbol}>{symbol} ({shares} owned)</option>
                                    ))}
                                </select>
                            </div>
                        </div>

                        <div className="nes-field mb-6">
                            <label htmlFor="sell_shares_field">Shares to Sell</label>
                            <input
                                type="number"
                                id="sell_shares_field"
                                name="shares"
                                className="nes-input is-dark text-white"
                                value={sale.shares}
                                onChange={handleSaleChange}
                                step="0.01"
                                min="0.01"
                                max={holdings[sale.symbol] || undefined}
                                required
                            />
                            {sale.symbol && (
                                <button
                                    type="button"
                                    className="nes-btn is-dark mt-2 text-xs"
                                    onClick={() => setSale({ ...sale, shares: holdings[sale.symbol] })}
                                >
                                    Sell all
                                </button>
                            )}
                        </div>

                        <p className="text-sm text-gray-400 mb-4">Your oldest shares are sold first</p>

                        <button type="submit" className="nes-btn is-error w-full text-xl">
                            SELL
                        </button>
                    </form>
                </div>
            )}

            {/* B: Investment Portfolio List */}
            <div className="max-w-4xl w-full nes-container is-dark with-title mb-10">
                <p className="title text-xl text-[#FFF9DB]">Investment Portfolio</p>

                {investments.length === 0 ? (
                    <div className="text-center py-8">
                        <p className="text-gray-400 text-lg mb-4">No investments yet</p>
                        <p className="text-gray-500 text-sm">Add your first investment using the form above</p>
                    </div>
                ) : (
                    <ul className="h-64 overflow-y-auto pr-4">
                        {investments.map(inv => (
                            <li key={inv.id} className="flex justify-between items-center py-3 border-b border-gray-700 last:border-b-0">
                                <div className="flex flex-col">
                                    <span className="text-lg font-bold">{inv.symbol}</span>
                                    <span className="text-sm text-gray-400">{inv.type} • {inv.shares} shares</span>
                                    <span className={`text-sm font-bold ${profitClass(inv.profitLoss)}`}>
                                        P/L: {formatProfit(inv.profitLoss)}
                                    </span>
                                </div>
                                <div className="text-right">
                                    <span className="text-xl font-bold">
                                        {formatCurrency(inv.currentValue || inv.totalCostBasis)}
                                    </span>
                                    <span className="block text-xs text-gray-500">
                                        Cost: {formatCurrency(inv.totalCostBasis)}
                                    </span>
                                    <span className="block text-xs text-gray-500">
                                        Current: £{inv.currentPricePerShare?.toFixed(2) || inv.purchasePricePerShare?.toFixed(2)}
                                    </span>
                                </div>
                            </li>
                        ))}
                    </ul>
                )}
            </div>

            {/* C: Trade History */}
            {trades.length > 0 && (
                <div className="max-w-4xl w-full nes-container is-dark with-title mb-10">
                    <p className="title text-xl text-[#FFF9DB]">Trade History</p>
                    <ul className="h-64 overflow-y-auto pr-4">
                        {trades.map(trade => (
                            <li key={trade.id} className="flex justify-between items-center py-3 border-b border-gray-700 last:border-b-0">
                                <div className="flex flex-col">
                                    <span className={`text-lg font-bold ${trade.side === 'BUY' ? 'text-[#87cefa]' : 'text-[#ffa500]'}`}>
                                        {trade.side} {trade.symbol}
                                    </span>
                                    <span className="text-sm text-gray-400">
                                        {new Date(trade.executedAt).toLocaleDateString()} • {trade.shares} @ £{trade.pricePerShare.toFixed(2)}
                                    </span>
                                </div>
                                <div className="text-right">
                                    <span className="text-xl font-bold">{formatCurrency(trade.total)}</span>
                                    {trade.realisedProfitLoss !== null && (
                                        <span className={`block text-xs font-bold ${profitClass(trade.realisedProfitLoss)}`}>
                                            {formatProfit(trade.realisedProfitLoss)}
                                        </span>
                                    )}
                                </div>
                            </li>
                        ))}
                    </ul>
                </div>
            )}
        </div>
    );
}
