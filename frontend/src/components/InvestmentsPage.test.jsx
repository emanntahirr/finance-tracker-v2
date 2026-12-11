import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import api from '../hooks/api';
import InvestmentsPage from './InvestmentsPage';

jest.mock('../hooks/api', () => ({ get: jest.fn(), post: jest.fn() }));
// same function every render, like the real AuthProvider
const mockAuth = { getToken: () => 'token' };
jest.mock('../auth/AuthContext', () => ({ useAuth: () => mockAuth }));
jest.mock('react-router-dom', () => ({ useNavigate: () => jest.fn() }), { virtual: true });
// d3 is an ES module jest can't load, and the chart has its own data call
jest.mock('./PortfolioHistoryChart', () => () => <div>chart</div>);

const lot = (id, symbol, shares, profitLoss) => ({
    id, symbol, shares, type: 'Stock', profitLoss,
    currentValue: 100, totalCostBasis: 100, currentPricePerShare: 50, purchasePricePerShare: 50,
});

// fake backend: what each GET returns, swapped out between tests
let backend;

beforeEach(() => {
    backend = {
        '/investments': [lot(1, 'IBM', 2, 10), lot(2, 'IBM', 1, -20)],
        '/investments/trades': [],
        '/investments/summary': {
            totalMarketValue: 300, unrealisedProfitLoss: -10, realisedProfitLoss: 0, totalProfitLoss: -10,
        },
        '/transactions/balance': 458.78,
    };
    api.get.mockImplementation(url => Promise.resolve({ data: backend[url] }));
    api.post.mockReset();
});

test('shows the balance from the backend', async () => {
    render(<InvestmentsPage />);
    expect(await screen.findByText('£458.78')).toBeInTheDocument();
});

test('losses keep their minus sign', async () => {
    render(<InvestmentsPage />);
    expect(await screen.findByText('P/L: -£20.00')).toBeInTheDocument();
    expect(screen.getByText('P/L: +£10.00')).toBeInTheDocument();
});

test('sell list groups purchases of the same stock', async () => {
    render(<InvestmentsPage />);
    expect(await screen.findByRole('option', { name: 'IBM (3 owned)' })).toBeInTheDocument();
});

test('failed buy shows the reason and keeps the page', async () => {
    api.post.mockRejectedValue({
        response: { data: { message: 'Not enough saved to buy this. It costs £541.22 and your balance is £458.78' } },
    });
    render(<InvestmentsPage />);

    userEvent.type(await screen.findByLabelText('Stock Symbol'), 'ibm');
    userEvent.type(screen.getByLabelText('Number of Shares'), '2');
    userEvent.click(screen.getByRole('button', { name: 'LOG INVESTMENT' }));

    expect(await screen.findByText(/Not enough saved to buy this/)).toBeInTheDocument();
    expect(screen.getByText('Investment Portfolio Manager')).toBeInTheDocument();
});

test('selling sends the symbol and shares then reloads', async () => {
    api.post.mockResolvedValue({ data: {} });
    render(<InvestmentsPage />);

    userEvent.selectOptions(await screen.findByLabelText('Stock'), 'IBM');
    userEvent.type(screen.getByLabelText('Shares to Sell'), '1.5');

    backend['/transactions/balance'] = 864.70;
    userEvent.click(screen.getByRole('button', { name: 'SELL' }));

    await waitFor(() => expect(api.post).toHaveBeenCalledWith('/investments/sell', { symbol: 'IBM', shares: 1.5 }));
    expect(await screen.findByText('£864.70')).toBeInTheDocument();
    expect(screen.getByText(/Sold 1.5 IBM/)).toBeInTheDocument();
});

test('sell all fills in every share owned', async () => {
    render(<InvestmentsPage />);

    userEvent.selectOptions(await screen.findByLabelText('Stock'), 'IBM');
    userEvent.click(screen.getByRole('button', { name: 'Sell all' }));

    expect(screen.getByLabelText('Shares to Sell')).toHaveValue(3);
});
