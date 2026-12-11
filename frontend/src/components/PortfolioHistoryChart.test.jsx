import { render, screen } from '@testing-library/react';
import api from '../hooks/api';
import PortfolioHistoryChart from './PortfolioHistoryChart';

jest.mock('../hooks/api', () => ({ get: jest.fn() }));

const history = (points) => api.get.mockResolvedValue({ data: points });

test('nothing bought yet', async () => {
    history([]);
    render(<PortfolioHistoryChart refreshKey={0} />);
    expect(await screen.findByText(/will show here once you buy something/)).toBeInTheDocument();
});

test('shows gain since starting', async () => {
    history([
        { date: '2026-11-02', value: 200, invested: 200 },
        { date: '2026-11-03', value: 240, invested: 200 },
    ]);
    render(<PortfolioHistoryChart refreshKey={0} />);
    expect(await screen.findByText('+£40.00 since you started')).toBeInTheDocument();
});

test('shows a loss with a minus sign', async () => {
    history([
        { date: '2026-11-02', value: 200, invested: 200 },
        { date: '2026-11-03', value: 180, invested: 200 },
    ]);
    render(<PortfolioHistoryChart refreshKey={0} />);
    expect(await screen.findByText('-£20.00 since you started')).toBeInTheDocument();
});

test('single day shows a point', async () => {
    history([{ date: '2026-11-02', value: 200, invested: 200 }]);
    const { container } = render(<PortfolioHistoryChart refreshKey={0} />);
    await screen.findByText(/since you started/);
    expect(container.querySelector('circle')).not.toBeNull();
});

test('error loading history', async () => {
    api.get.mockRejectedValue(new Error('down'));
    render(<PortfolioHistoryChart refreshKey={0} />);
    expect(await screen.findByText("Couldn't load portfolio history")).toBeInTheDocument();
});
