import React, { useEffect, useState } from 'react';
import * as d3 from 'd3';
import api from '../hooks/api';

const WIDTH = 800;
const HEIGHT = 260;
const MARGIN = { top: 16, right: 16, bottom: 28, left: 64 };

// refreshKey changes after every buy/sell so the chart reloads
export default function PortfolioHistoryChart({ refreshKey }) {
    const [points, setPoints] = useState([]);
    const [error, setError] = useState(null);

    useEffect(() => {
        api.get('/investments/history')
            .then(res => setPoints(res.data.map(p => ({ ...p, date: new Date(p.date) }))))
            .catch(() => setError("Couldn't load portfolio history"));
    }, [refreshKey]);

    if (error) {
        return <p className="text-[#ff6347] text-center">{error}</p>;
    }
    if (points.length === 0) {
        return <p className="text-gray-400 text-center py-8">Your portfolio's value will show here once you buy something</p>;
    }

    const x = d3.scaleTime()
        .domain(d3.extent(points, p => p.date))
        .range([MARGIN.left, WIDTH - MARGIN.right]);

    const maxY = d3.max(points, p => Math.max(p.value, p.invested)) || 1;
    const y = d3.scaleLinear()
        .domain([0, maxY * 1.1])
        .nice()
        .range([HEIGHT - MARGIN.bottom, MARGIN.top]);

    const line = (key) => d3.line()
        .x(p => x(p.date))
        .y(p => y(p[key]))(points);

    const latest = points[points.length - 1];
    const gain = latest.value - latest.invested;

    return (
        <div>
            <div className="flex justify-between mb-2 text-sm">
                <span>
                    <span className="text-[#90ee90]">■</span> Worth
                    <span className="ml-4 text-[#FFF9DB]">■</span> Put in
                </span>
                <span className={gain >= 0 ? 'text-[#90ee90]' : 'text-[#ff6347]'}>
                    {gain >= 0 ? '+' : '-'}£{Math.abs(gain).toFixed(2)} since you started
                </span>
            </div>

            <svg viewBox={`0 0 ${WIDTH} ${HEIGHT}`} className="w-full">
                {y.ticks(4).map(tick => (
                    <g key={tick}>
                        <line x1={MARGIN.left} x2={WIDTH - MARGIN.right} y1={y(tick)} y2={y(tick)} stroke="#2a3060" />
                        <text x={MARGIN.left - 8} y={y(tick)} dy="0.35em" textAnchor="end" fill="#9ca3af" fontSize="12">
                            £{tick}
                        </text>
                    </g>
                ))}

                {x.ticks(5).map(tick => (
                    <text key={tick.toISOString()} x={x(tick)} y={HEIGHT - 8} textAnchor="middle" fill="#9ca3af" fontSize="12">
                        {d3.timeFormat('%d %b')(tick)}
                    </text>
                ))}

                <path d={line('invested')} fill="none" stroke="#FFF9DB" strokeWidth="2" strokeDasharray="6 4" />
                <path d={line('value')} fill="none" stroke="#90ee90" strokeWidth="3" />

                {/* one day of history has no line yet so show the point */}
                {points.length === 1 && (
                    <circle cx={x(latest.date)} cy={y(latest.value)} r="5" fill="#90ee90" />
                )}
            </svg>
        </div>
    );
}
