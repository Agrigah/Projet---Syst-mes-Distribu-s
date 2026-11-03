export interface Customer {
  id?: number;
  name: string;
  email: string;
}

export interface BankAccount {
  id?: string;
  createdAt?: string;
  type: string;
  balance: number;
  customerId: number;
  customer?: Customer;
}
